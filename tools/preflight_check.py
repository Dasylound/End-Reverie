#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
End Reverie 启动崩溃预检门禁。

历次启动崩溃全部来自 Mixin 链路，本脚本把可直接静态检出的坑一次性拦下：
  1. @Mixin 类是否全部注册进 end_reverie.mixins.json，注册项是否都有源码
  2. accessor 包接口是否为纯接口，且是否确实由某个已注册 Mixin 实现
  3. mixin 包禁区：包外代码不得直接引用 mixin 包内的类（IllegalClassLoadError）
  4. refmap 键是否与注册项一一对应，注入方法是否都有 refmap 条目
  5. 注入目标类、@Shadow 字段、注入方法、@At(INVOKE) 目标方法是否真实存在
  6. zh_cn.json / en_us.json 键是否完全对齐
  7. 打包 jar 内的 class 与资源是否与当前源码/资源一致

用法：
  python tools/preflight_check.py --project . --jar build/libs/end_reverie-0.3.0.jar
  python tools/preflight_check.py --project . --classes <javac 输出目录> --userdev-jar <forge userdev jar>
"""

import argparse
import json
import os
import re
import sys
import zipfile

PKG = "io.github.dasylound.end_reverie"
MIXIN_PKG = PKG + ".mixin"
ACCESSOR_PKG = PKG + ".accessor"

DEFAULT_USERDEV = (
    "C:/Users/33746/Desktop/End-Reverie/.gradle/mavenizer/repo/net/minecraftforge/"
    "forge/1.21.11-61.2.5/forge-1.21.11-61.2.5.jar"
)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def java_files(root):
    out = []
    for base, _, files in os.walk(root):
        for name in files:
            if name.endswith(".java"):
                out.append(os.path.join(base, name))
    return sorted(out)


def bytecode_name(fqn):
    """把 Java 源码里的嵌套类写法转成 JVM 类名（pkg.Outer$Inner）。"""
    parts = fqn.split(".")
    for i, part in enumerate(parts):
        if part[:1].isupper():
            return ".".join(parts[:i + 1]) + ("$" + "$".join(parts[i + 1:]) if i + 1 < len(parts) else "")
    return fqn


def simple_to_fqn(text):
    """从 import 语句建立 简单类名 -> JVM 全限定名 映射。"""
    mapping = {}
    for imp in re.findall(r"^\s*import\s+(?:static\s+)?([\w.]+);", text, re.M):
        mapping[imp.split(".")[-1]] = bytecode_name(imp)
    return mapping


def mixin_targets(text, mapping):
    """解析 @Mixin(...) 中的目标类全限定名。"""
    targets = []
    for m in re.finditer(r"@Mixin\s*\((.*?)\)\s*(?:public|abstract|final|class|interface)", text, re.S):
        body = m.group(1)
        for name in re.findall(r'"([\w.$]+)"', body):
            targets.append(name)
        for expr in re.findall(r"\b([\w.]+)\.class", body):
            first, *rest = expr.split(".")
            if first in mapping:
                targets.append(mapping[first] + ("$" + "$".join(rest) if rest else ""))
            else:
                targets.append(bytecode_name(expr) if "." in expr else "UNKNOWN:" + expr)
    return targets


def injected_methods(text):
    """提取所有 @Inject / @Redirect / @Modify* 的 method 名称。"""
    names = []
    for m in re.finditer(r'@(?:Inject|Redirect|ModifyConstant|ModifyArgs|ModifyArg|ModifyVariable|ModifyExpressionValue|WrapOperation)\s*\((.*?)\)\s*(?:private|public|protected|static|void)', text, re.S):
        for val in re.findall(r'method\s*=\s*"([^"]+)"', m.group(1)):
            names.append(val.split("(")[0])
    return names


def invoke_targets(text):
    """提取 @At(value = "INVOKE", target = "L...;method(...)") 中的 (类名, 方法名)。"""
    out = []
    for m in re.finditer(r'target\s*=\s*"L([\w/$]+);(\w+)\(', text):
        out.append((m.group(1).replace("/", "."), m.group(2)))
    return out


def modify_variable_handlers(text):
    """提取 @ModifyVariable 注解体 + 紧随其后的处理器形参列表。"""
    out = []
    pattern = re.compile(
        r'@ModifyVariable\s*\((.*?)\)\s*'
        r'(?:private|public|protected)\s+(?:static\s+)?[\w.<>\[\], ?]+\s+[\w$]+\s*\(([^)]*)\)',
        re.S,
    )
    for m in pattern.finditer(text):
        out.append((m.group(1), [p.strip() for p in m.group(2).split(",") if p.strip()]))
    return out


def simple_type(param):
    """把 javap 类型或 Java 形参归一化为简单类型名（去掉形参名、包名、varargs、数组）。"""
    t = param.strip().replace("...", "[]")
    parts = t.split()
    if len(parts) >= 2 and re.fullmatch(r'[A-Za-z_$][\w$]*(\[\])*', parts[-1]):
        t = " ".join(parts[:-1])
    return t.replace("[]", "").split(".")[-1]


def shadow_fields(text):
    """提取 @Shadow 声明的字段名。"""
    out = []
    for m in re.finditer(r"@Shadow\s*(?:\([^)]*\)\s*)?[\w.<>\[\], ?]+\s+(\w+)\s*(?:=|;)", text):
        out.append(m.group(1))
    return out


class Checker:
    def __init__(self, project, userdev_jar, javap_bin=""):
        self.project = os.path.abspath(project)
        self.src = os.path.join(self.project, "src/main/java")
        self.res = os.path.join(self.project, "src/main/resources")
        self.userdev = userdev_jar
        self.javap_bin = javap_bin
        self.javap_cache = {}
        self.errors = []
        self.warnings = []
        self.info = []

    def fail(self, msg):
        self.errors.append(msg)

    def warn(self, msg):
        self.warnings.append(msg)

    def note(self, msg):
        self.info.append(msg)

    def javap(self, fqn):
        if not self.userdev or not os.path.isfile(self.userdev):
            return None
        if fqn in self.javap_cache:
            return self.javap_cache[fqn]
        import subprocess
        candidates = [self.javap_bin] if self.javap_bin else []
        candidates += [
            os.environ.get("JAVA_HOME", "") + "/bin/javap.exe",
            "C:/Users/33746/jdk/jdk-21/bin/javap.exe",
            "javap.exe",
        ]
        tools = next((c for c in candidates if c and (os.path.isfile(c) or c == "javap.exe")), "javap.exe")
        cmd = [tools, "-p", "-cp", self.userdev, fqn]
        try:
            r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=30)
            out = r.stdout if r.returncode == 0 else ""
        except Exception as e:
            self.warn("无法调用 javap 检查 %s: %s" % (fqn, e))
            out = ""
        self.javap_cache[fqn] = out
        return out

    def javap_callsites(self, fqn):
        """javap -c -v：用于核验 @At(INVOKE) 在调用类常量池里的真实 Methodref。"""
        key = "callsites:" + fqn
        if key in self.javap_cache:
            return self.javap_cache[key]
        import subprocess
        candidates = [self.javap_bin] if self.javap_bin else []
        candidates += [
            os.environ.get("JAVA_HOME", "") + "/bin/javap.exe",
            "C:/Users/33746/jdk/jdk-21/bin/javap.exe",
            "javap.exe",
        ]
        tools = next((c for c in candidates if c and (os.path.isfile(c) or c == "javap.exe")), "javap.exe")
        cmd = [tools, "-c", "-v", "-cp", self.userdev, fqn]
        try:
            r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=40)
            out = r.stdout if r.returncode == 0 else ""
        except Exception as e:
            self.warn("无法调用 javap -c -v 检查 %s: %s" % (fqn, e))
            out = ""
        self.javap_cache[key] = out
        return out

    def check_mixin_registry(self):
        cfg_path = os.path.join(self.res, "end_reverie.mixins.json")
        ref_path = os.path.join(self.res, "end_reverie.refmap.json")
        cfg = json.loads(read(cfg_path))
        refmap = json.loads(read(ref_path))["mappings"]
        registered = set(cfg.get("mixins", []) + cfg.get("client", []) + cfg.get("server", []))
        mixin_dir = os.path.join(self.src, PKG.replace(".", "/"), "mixin")
        files = {f[:-5]: f for f in os.listdir(mixin_dir) if f.endswith(".java")}

        for name in sorted(registered - set(files)):
            self.fail("mixins.json 注册了不存在的 Mixin: " + name)
        for name in sorted(set(files) - registered):
            self.fail("Mixin 源码未注册到 mixins.json: " + name)
        for name in sorted(registered & set(files)):
            if name not in refmap:
                self.fail("refmap 缺少 Mixin 条目: " + name)

        for path in java_files(self.src):
            text = read(path)
            rel = os.path.relpath(path, self.src).replace("\\", "/")
            pkg = os.path.dirname(rel).replace("/", ".")
            name = os.path.basename(path)[:-5]
            mapping = simple_to_fqn(text)

            in_mixin_pkg = pkg == MIXIN_PKG
            if not in_mixin_pkg and re.search(r"\bimport\s+" + re.escape(MIXIN_PKG) + r"\.", text):
                self.fail("包禁区：包外类直接引用了 mixin 包 -> " + rel)

            if pkg == ACCESSOR_PKG and name.endswith("Accessor"):
                if "@Mixin" in text:
                    self.fail("accessor 接口不得标 @Mixin（必须注册并 implements）: " + rel)
                impls = []
                for other in java_files(os.path.join(self.src, PKG.replace(".", "/"), "mixin")):
                    if re.search(r"implements\s+[\w.]*\b" + re.escape(name) + r"\b", read(other)):
                        impls.append(os.path.basename(other))
                if not impls:
                    self.fail("accessor 接口没有任何 Mixin 实现: " + rel)
                else:
                    self.note("accessor 正常: %s <- %s" % (name, ", ".join(impls)))

            if not in_mixin_pkg:
                continue

            targets = mixin_targets(text, mapping)
            methods = injected_methods(text)
            shadows = shadow_fields(text)
            invokes = invoke_targets(text)
            entries = refmap.get(name, {})

            known_methods = set(methods) | {m for _, m in invokes}
            known_fields = set(shadows)
            for key in entries:
                if key.startswith("method:"):
                    mname = key[len("method:"):]
                    if mname not in known_methods:
                        self.fail("refmap 出现与注入点无关的条目: %s -> %s" % (name, key))
                elif key.startswith("field:"):
                    fname = key[len("field:"):]
                    if fname not in known_fields:
                        self.fail("refmap 出现与 @Shadow 无关的条目: %s -> %s" % (name, key))

            if not self.userdev or not os.path.isfile(self.userdev):
                continue
            for fqn in targets:
                if fqn.startswith("UNKNOWN:"):
                    self.warn("无法解析 @Mixin 目标类: %s (%s)" % (name, fqn))
                    continue
                out = self.javap(fqn)
                if not out:
                    self.fail("目标类不存在于 Minecraft 1.21.11: %s -> %s" % (name, fqn))
                    continue
                for field in shadows:
                    if not re.search(r"\b" + re.escape(field) + r";", out) and not re.search(r"\b" + re.escape(field) + r"\(", out):
                        self.fail("@Shadow 目标不存在: %s -> %s.%s" % (name, fqn, field))
                for method in methods:
                    if method == "<init>" or method.startswith("<"):
                        continue
                    if not re.search(r"\b" + re.escape(method) + r"\(", out):
                        self.fail("注入方法不存在: %s -> %s.%s" % (name, fqn, method))
                # @ModifyVariable 处理器签名：首个形参为被修改变量，其余必须与目标方法形参逐一对应
                for ann, handler_params in modify_variable_handlers(text):
                    method_m = re.search(r'method\s*=\s*"([^"]+)"', ann)
                    if not method_m:
                        continue
                    tname = method_m.group(1).split("(")[0]
                    dm = re.search(r"\b" + re.escape(tname) + r"\(([^)]*)\)", out)
                    if not dm or not handler_params:
                        continue
                    target_params = [p.strip() for p in dm.group(1).split(",") if p.strip()]
                    actual = [simple_type(p) for p in handler_params[1:]]
                    expected = [simple_type(p) for p in target_params]
                    if actual != expected:
                        self.fail(
                            "@ModifyVariable 处理器签名不匹配: %s -> %s.%s "
                            "期望 (%s) 实际 (%s)"
                            % (name, fqn, tname,
                               ", ".join([simple_type(handler_params[0])] + expected),
                               ", ".join(simple_type(p) for p in handler_params))
                        )
                    ordinal_m = re.search(r'ordinal\s*=\s*(\d+)', ann)
                    if ordinal_m and re.search(r'argsOnly\s*=\s*true', ann):
                        matched = sum(1 for t in expected if t == simple_type(handler_params[0]))
                        if int(ordinal_m.group(1)) >= matched:
                            self.fail(
                                "@ModifyVariable ordinal 越界: %s -> %s.%s (ordinal=%s, 同类参数=%d)"
                                % (name, fqn, tname, ordinal_m.group(1), matched)
                            )
            for owner, method in invokes:
                out = self.javap(owner)
                declared = bool(out and re.search(r"\b" + re.escape(method) + r"\(", out))
                if not declared:
                    # 继承方法（如 Feature.setBlock）或 Forge 补丁接口的调用点：
                    # Mixin 实际匹配的是调用类常量池中的 Methodref/InterfaceMethodref
                    sig = owner.replace(".", "/") + "." + method + ":"
                    for fqn in targets:
                        if fqn.startswith("UNKNOWN:"):
                            continue
                        cs = self.javap_callsites(fqn)
                        if sig in cs:
                            declared = True
                            break
                if not declared:
                    self.fail("@At(INVOKE) 目标不存在: %s -> %s.%s" % (name, owner, method))

        self.note("Mixin 注册/映射闭环: %d 个" % len(registered))

    def check_item_models(self):
        """校验 items/*.json 的模型类型与属性 ID 属于 1.21.11 已注册集合。"""
        valid_types = {
            "minecraft:model", "minecraft:composite", "minecraft:select",
            "minecraft:range_dispatch", "minecraft:condition", "minecraft:special",
            "minecraft:bundle/selected_item",
        }
        valid_range_props = {
            "minecraft:" + p for p in (
                "custom_model_data", "bundle/fullness", "damage", "cooldown", "time",
                "compass", "crossbow/pull", "use_cycle", "use_duration", "count",
            )
        }
        items_dir = os.path.join(self.res, "assets/end_reverie/items")
        checked = 0
        for name in sorted(os.listdir(items_dir)):
            if not name.endswith(".json"):
                continue
            rel = "assets/end_reverie/items/" + name
            try:
                obj = json.loads(read(os.path.join(items_dir, name)))
            except Exception as e:
                self.fail("物品模型 JSON 无法解析: %s (%s)" % (rel, e))
                continue
            checked += 1
            stack = [obj]
            while stack:
                cur = stack.pop()
                if isinstance(cur, dict):
                    t = cur.get("type")
                    if isinstance(t, str) and t.startswith("minecraft:") and t not in valid_types:
                        self.fail("未知物品模型类型 ID: %s -> %s" % (rel, t))
                    if t == "minecraft:range_dispatch":
                        prop = cur.get("property")
                        if prop not in valid_range_props:
                            self.fail("range_dispatch 属性 ID 不合法: %s -> %s" % (rel, prop))
                    for v in cur.values():
                        stack.append(v)
                elif isinstance(cur, list):
                    stack.extend(cur)
        self.note("物品模型类型校验: %d 个" % checked)

    def check_lang(self):
        lang_dir = os.path.join(self.res, "assets/end_reverie/lang")
        zh = json.loads(read(os.path.join(lang_dir, "zh_cn.json")))
        en = json.loads(read(os.path.join(lang_dir, "en_us.json")))
        only_zh = sorted(set(zh) - set(en))
        only_en = sorted(set(en) - set(zh))
        if only_zh:
            self.fail("en_us.json 缺少 %d 条: %s" % (len(only_zh), only_zh[:8]))
        if only_en:
            self.fail("zh_cn.json 缺少 %d 条: %s" % (len(only_en), only_en[:8]))
        if any("\u4e00" <= c <= "\u9fff" for v in en.values() for c in v):
            self.fail("en_us.json 中混入中文")
        self.note("语言文件对齐: zh_cn=%d, en_us=%d" % (len(zh), len(en)))

    def check_jar(self, jar_path, classes_dir):
        if not jar_path or not os.path.isfile(jar_path):
            self.warn("未找到 jar，跳过打包一致性检查")
            return
        with zipfile.ZipFile(jar_path) as z:
            names = set(z.namelist())
            cfg = json.loads(read(os.path.join(self.res, "end_reverie.mixins.json")))
            registered = set(cfg.get("mixins", []) + cfg.get("client", []) + cfg.get("server", []))
            mixin_classes = {
                PKG.replace(".", "/") + "/mixin/" + n.replace(".", "/") + ".class"
                for n in registered
            }
            missing = sorted(mixin_classes - names)
            if missing:
                self.fail("jar 内缺少已注册 Mixin 的 class: " + ", ".join(missing))
            for rel in ["end_reverie.mixins.json", "end_reverie.refmap.json",
                        "assets/end_reverie/lang/zh_cn.json", "assets/end_reverie/lang/en_us.json"]:
                src_bytes = open(os.path.join(self.res, rel.replace("/", os.sep)), "rb").read()
                if rel not in names or z.read(rel) != src_bytes:
                    self.fail("jar 内资源与源码不一致: " + rel)
            if classes_dir and os.path.isdir(classes_dir):
                written = set()
                for base, _, files in os.walk(classes_dir):
                    for f in files:
                        if f.endswith(".class"):
                            written.add(os.path.relpath(os.path.join(base, f), classes_dir).replace("\\", "/"))
                on_disk = {n for n in names if n.endswith(".class")}
                if written != on_disk:
                    self.fail("jar 内 class 与最新编译输出不一致（缺 %d / 多 %d）"
                              % (len(written - on_disk), len(on_disk - written)))
            self.note("jar 一致性通过: %d 条目" % len(names))

    def run(self, jar_path, classes_dir):
        self.check_mixin_registry()
        self.check_item_models()
        self.check_lang()
        self.check_jar(jar_path, classes_dir)
        for line in self.info:
            print("[OK]   " + line)
        for line in self.warnings:
            print("[WARN] " + line)
        for line in self.errors:
            print("[FAIL] " + line)
        print("--- 预检结果: %d 错误, %d 警告 ---" % (len(self.errors), len(self.warnings)))
        return 1 if self.errors else 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--project", default=".")
    ap.add_argument("--jar", default="")
    ap.add_argument("--classes", default="")
    ap.add_argument("--userdev-jar", default=DEFAULT_USERDEV)
    ap.add_argument("--javap", default="")
    args = ap.parse_args()
    checker = Checker(args.project, args.userdev_jar, args.javap)
    sys.exit(checker.run(args.jar, args.classes))


if __name__ == "__main__":
    main()
