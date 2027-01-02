#!/usr/bin/env python3
"""Rigorous i18n export / validate / merge utility for Ag-reborn (all 10 namespaces)."""

from __future__ import annotations

import argparse
import glob
import json
import os
import re
import sys
import zipfile
from collections import OrderedDict

REPO_SOURCE = "/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo/source"
SRC_ROOT = os.path.join(REPO_SOURCE, "src")
TE_JAR = os.path.join(REPO_SOURCE, "integration", "titan-ecology", "titan-ecology-expansion-0.1.0.jar")
WORK_DIR = "/Volumes/Lenovo/tmp/i18n_work_20270102"

# Strict Java Formatter specifier (avoid matching "20% of" as "% o"!)
FMT_RE = re.compile(r'%(?:\d+\$)?[-+#0,(]*\d*(?:\.\d+)?[sdifFeEgGxXobhcCaA]')
MUSTACHE_RE = re.compile(r'\{\{[a-zA-Z0-9_.-]+\}\}')
CJK_RE = re.compile(r'[\u4e00-\u9fff]')
KANA_RE = re.compile(r'[\u3040-\u30ff]')

# Simplified-only characters that should NOT appear in Traditional Chinese (zh_tw).
# Carefully exclude dual-form chars that are valid in TW (e.g. 后/面/台/只/干/范/制? Wait: 制 is valid in TW for 制度, but 機製 is wrong!).
TW_SIMP_ONLY = set(
    "门开关闭电风气发车国学医书乐图记说设证语这为与个们时产从会进过还关线点变动现长师马鸟鱼龙"
    "体岗准松复护币实对将导层局尽属岁币帮带庆应废异张归强录彻态怀恋总恶恼惊惩愿成战"
    "户扑执扩扫扬扭扰把报担拥拨择括挂指换损摇摄摆击断无旧时显晋晓暂术机杀杂权条来杨"
    "极构果枪枫枯架柄柏染柜柠查标栈栋栏树校样核根格桂桃案桌桥梦检楼横欢残毁毕毛池"
    "没泽洁浅测济浏浮涂润涨混清渔渗温湾湿溃溅滤滩灭灯灵灾炉炼烂烦烧热焦焰营燃爆"
    "爱爷牵特状犹独狭狮狼猎猪猫献环现玻画畅疯疾症痛瘫发皱盐监盖盘眉瞬砖矿码砂砸"
    "硕确碍碎磁积称移程税稳穷窃窑窗窜竖竞笔笼签简算管箭箱节范获荣药荷莱营蓝藏虚"
    "虽虾蚁虫蚀蛮补装袭裤见观规视览觉触誉计订认讨让训议讯讲论讽访设许诉诊评识词译"
    "试诗话该详语误诱请诸读课谁调谅谈谋谎谜谢谣谨谷贝贞负财责贤败货质贩贪贫购贯"
    "贱贴贵贷贸费贺贼资赋赏赐赔赖赚赛赞赢赶趋跃距跨路践蹈车轨轩转轮软轻载轿较辅"
    "辆辈辉辑输辞边达迁过迈运还这进远违连迟迹选适递遗遥邓邮邻郑部都酱酿采里重针"
    "钟钢钱钳钻铁铃铅银铸铺链销锁锄锅锋错锡锤锦键锻镜镰闪间闷闹闻阁阅阈队阶际陆"
    "陈险随隐难隶静领频颖颗题颜额颤风飞食饭饮饰饱饼馆首香骑骗骤骨高魂鱼鲜鸟鸡鸣"
    "鸦鸭鸿鹅鹰鹿麦麻黄黑默齐齿龄龟"
) - set("面制复干台发只后松")  # Exclude chars valid in specific TW words; we check bigrams below!

# Note: keep single-char checks super clean (remove chars that legitimately occur in TW like 复 in 複? No, 复 is U+590D which is NEVER TW! 複 is U+8907! Wait: 复 IS simplified-only!)
TW_SIMP_ONLY = set(
    "门开关闭电风气发车国学医书乐图记说设证语这为与个们时产从会进过还关线点变动现长师马鸟鱼龙"
    "体岗准复护币实对将导层局尽属岁帮带庆应废异张归强录彻态怀恋总恶恼惊惩战"
    "扑执扩扫扬扰报担拥拨择换损摇摄摆击断无旧显晋晓暂术机杀杂权条来杨极构枪枫柜标栈栋栏树样检楼横"
    "欢残毁毕泽洁浅测济浏浮润涨渔渗温湾湿溃溅滤滩灭灯灵灾炉炼烂烦烧热焦"
    "爱爷牵状犹独狭狮狼猎猪猫献环现画畅疯瘫皱盐监盖盘砖矿码硕确碍积称税稳穷窃窑窜竖竞"
    "笔笼签简获荣药莱蓝藏虽虾蚁虫蚀蛮补装袭裤见观规视览觉触誉"
    "计订认讨让训议讯讲论讽访设许诉诊评识词译试诗话该详语误诱请诸读课谁调谅谈谋谎谜谢谣谨"
    "贞负财责贤败货质贩贪贫购贯贱贴贵贷贸费贺贼资赋赏赐赔赖赚赛赞赢赶趋跃距践蹈"
    "轨轩转轮软轻载轿较辅辆辈辉辑输辞边达迁迈运远违连迟迹选适递遗遥邓邮邻郑酱酿"
    "针钟钢钱钳钻铁铃铅银铸铺链销锁锄锅锋错锡锤锦键锻镜镰闪闷闹闻阁阅阈"
    "队阶际陆陈险随隐难隶静领频颖颗题颜额颤飞饭饮饰饱饼馆骑骗骤鲜鸡鸣鸦鸭鸿鹅鹰麦齐齿龄龟"
) - set("焦算管核燃瞬砂碎窗跨局浮狼藏距蹈")

TW_BAD_WORDS = [
    "產命", "休訊", "取毒", "慧力", "恢複", "修複", "機製", "複活", "複原",
    "医護", "自定義", "服務器", "數據庫", "文件夾", "下載", "上傳",
    "默认", "设置", "按钮", "界面", "加载", "保存", "启用", "关闭", "网络",
    "菜单", "背包", "鼠标", "键盘", "屏幕", "信息", "列表", "错误",
    "权限", "任务", "属性", "冷却", "伤害", "护盾", "经验", "等级",
    "瞄准", "准星", "准確", "松開", "炮臺", "超電磁炮", "学园都市", "亚雷斯塔",
    "欧提努斯", "迪迦", "哥斯拉", "魔斯拉", "贝利亚", "赛罗",
]

# Known allowlist for non-translated proper names / titles / acronyms
PROPER_EN_ALLOW = {
    "academy.media.", "ac.media.", "itemGroup.AcademyCraft", "ascalon.aca_omnitrix.banner_",
}
PROPER_TERMS = re.compile(
    r'\b(AcademyCraft|Minecraft|NeoForge|GeckoLib|Yes Steve Model|YSM|OpenGL|Shader|GLSL|FPS|HDR|RGB|RGBA|HUD|UI|GUI|CP|HP|SP|MP|XP|LV|Lv|EX|T[0-7]|G[1-4]|D\d+|OT\d+|NT\d+|AIM|ID|URL|API|CPU|GPU|RAM|USB|BGM|SFX|OS|PVE|PVP|PvE|PvP|AOE|AoE|DPS|EMP|ATLAS|KAIJU|ACLAB|AC|AR|SMG|EMP|MK|II|III|IV|VI|VII|VIII|IX|XI|XII|Only My Railgun|Sister\'s Noise|Level 5|Level 6|Anti-Skill|Judgment|Omnitrix|Ascalon|XLR8|Ben 10|Alien X|Tiga|Dyna|Gaia|Mebius|Zero|Belial|Geed|Orb|Z|Blazar|Noa|Leo|Godzilla|Kiryu|Mothra|Rodan|Gigan|Anguirus|Hedorah|Megalon|Battra|Biollante|Destoroyah|King Ghidorah|SpaceGodzilla|Shimo|Kong|MUTO|Krypton|Rao|Kandor|Namek|Polunga|Babel|L77|Item|ITEM|SCHOOL|GROUP|MEMBER|BLOCK|Gekota)\b'
)

def discover_namespaces() -> dict[str, dict[str, str]]:
    """Return {ns: {lang_code: filepath}} for all src/ modules (excluding titanecology jar)."""
    out: dict[str, dict[str, str]] = {}
    for path in sorted(glob.glob(os.path.join(SRC_ROOT, "*", "resources", "assets", "*", "lang", "*.json"))):
        parts = path.split(os.sep)
        ns = parts[-3]
        code = os.path.splitext(parts[-1])[0]
        out.setdefault(ns, {})[code] = path
    return out

def load_ns_langs(ns: str) -> dict[str, dict[str, str]]:
    if ns == "titanecology":
        res = {}
        with zipfile.ZipFile(TE_JAR) as z:
            for name in sorted(z.namelist()):
                if name.startswith("assets/titanecology/lang/") and name.endswith(".json"):
                    code = os.path.splitext(os.path.basename(name))[0]
                    res[code] = json.loads(z.read(name).decode("utf-8"), object_pairs_hook=OrderedDict)
        return res
    ns_map = discover_namespaces()
    res = {}
    for code, path in ns_map[ns].items():
        with open(path, "r", encoding="utf-8") as f:
            res[code] = json.load(f, object_pairs_hook=OrderedDict)
    return res

def fmt_sig(s: str) -> list[str]:
    return sorted(FMT_RE.findall(s))

def mustache_sig(s: str) -> list[str]:
    return sorted(MUSTACHE_RE.findall(s))

def validate_pair(ns: str, lang: str, target: dict[str, str], ref_en: dict[str, str], ref_zh: dict[str, str]) -> list[str]:
    errs: list[str] = []
    missing = sorted(set(ref_en) - set(target))
    extra = sorted(set(target) - set(ref_en))
    if missing:
        errs.append(f"[{ns}.{lang}] MISSING {len(missing)} keys (sample: {missing[:5]})")
    if extra:
        errs.append(f"[{ns}.{lang}] EXTRA {len(extra)} keys (sample: {extra[:5]})")

    for k in sorted(set(ref_en) & set(target)):
        tv = target[k]
        if not isinstance(tv, str):
            errs.append(f"[{ns}.{lang}] NON_STRING {k}")
            continue
        ev = str(ref_en[k])
        zv = str(ref_zh[k])
        if not tv.strip() and ev.strip():
            errs.append(f"[{ns}.{lang}] EMPTY {k}")
        if fmt_sig(tv) != fmt_sig(ev):
            errs.append(f"[{ns}.{lang}] FMT_MISMATCH {k}: got={fmt_sig(tv)} exp={fmt_sig(ev)} | tv={tv!r}")
        if mustache_sig(tv) != mustache_sig(ev):
            errs.append(f"[{ns}.{lang}] MUSTACHE_MISMATCH {k}: got={mustache_sig(tv)} exp={mustache_sig(ev)}")
        if tv.count("\n") != ev.count("\n"):
            errs.append(f"[{ns}.{lang}] NEWLINE_DIFF {k}: got={tv.count(chr(10))} exp={ev.count(chr(10))}")
        if tv.count("§") != ev.count("§"):
            errs.append(f"[{ns}.{lang}] SECTION_SIGN_DIFF {k}: got={tv.count('§')} exp={ev.count('§')}")
        # Check literal '%' escaping parity when String.format markers exist in key
        if ev.count("%%") != tv.count("%%") and (fmt_sig(ev) or "%%" in ev):
            errs.append(f"[{ns}.{lang}] PCTPCT_DIFF {k}: got={tv.count('%%')} exp={ev.count('%%')}")

        if lang == "en_us":
            if CJK_RE.search(tv) and not k.startswith("hud.academy.highpower.number.unit."):
                errs.append(f"[{ns}.{lang}] EN_HAS_CJK {k}: {tv[:60]!r}")
        elif lang == "zh_tw":
            simp = sorted(set(tv) & TW_SIMP_ONLY)
            if simp:
                errs.append(f"[{ns}.{lang}] TW_SIMP_CHAR {k} {''.join(simp)}: {tv[:60]!r}")
            for bw in TW_BAD_WORDS:
                if bw in tv:
                    errs.append(f"[{ns}.{lang}] TW_BAD_WORD {k} ({bw}): {tv[:60]!r}")
        elif lang == "ja_jp":
            if any(k.startswith(p) for p in PROPER_EN_ALLOW):
                continue
            cleaned = PROPER_TERMS.sub("", FMT_RE.sub("", MUSTACHE_RE.sub("", tv)))
            if not CJK_RE.search(cleaned) and not KANA_RE.search(cleaned):
                if re.search(r'[A-Za-z]{4,}\s+[A-Za-z]{3,}', cleaned):
                    errs.append(f"[{ns}.{lang}] JA_UNTRANSLATED_EN {k}: {tv[:70]!r}")
        elif lang == "fr_fr":
            if CJK_RE.search(tv) or KANA_RE.search(tv):
                errs.append(f"[{ns}.{lang}] FR_HAS_CJK {k}: {tv[:60]!r}")
            if not any(k.startswith(p) for p in PROPER_EN_ALLOW):
                # Flag exact copy of long English sentence
                if tv == ev and len(ev) > 14 and re.search(r'\b(the|with|your|from|when|hold|tap|press|right-click|damage|shield|target|enemy|enemies|click|mode|block|item|spawn|unlock)\b', ev, re.I):
                    errs.append(f"[{ns}.{lang}] FR_COPIED_EN {k}: {tv[:70]!r}")
    return errs

def cmd_export(_args: argparse.Namespace) -> None:
    os.makedirs(WORK_DIR, exist_ok=True)
    all_ns = sorted(list(discover_namespaces().keys()) + ["titanecology"])
    manifest = {}
    for ns in all_ns:
        langs = load_ns_langs(ns)
        zh, en = langs["zh_cn"], langs["en_us"]
        # Export side-by-side reference for every namespace
        ref = OrderedDict((k, {"zh_cn": zh[k], "en_us": en[k]}) for k in en)
        ref_path = os.path.join(WORK_DIR, f"ref_{ns}.json")
        with open(ref_path, "w", encoding="utf-8") as f:
            json.dump(ref, f, ensure_ascii=False, indent=2)
        manifest[ns] = {"keys": len(en), "existing": sorted(langs.keys())}

        if ns == "academy":
            # Export exact delta slices for academy ja_jp (missing + untranslated EN + fmt bugs) & zh_tw (missing + bad chars/words)
            ja = langs["ja_jp"]
            tw = langs["zh_tw"]
            ja_todo = OrderedDict()
            for k in en:
                ev = str(en[k])
                jv = ja.get(k)
                reason = None
                if jv is None:
                    reason = "missing"
                elif fmt_sig(str(jv)) != fmt_sig(ev):
                    reason = "fmt"
                elif not any(k.startswith(p) for p in PROPER_EN_ALLOW):
                    cleaned = PROPER_TERMS.sub("", FMT_RE.sub("", MUSTACHE_RE.sub("", str(jv))))
                    if (str(jv) == ev and len(ev) > 4 and re.search(r'[A-Za-z]{3,}', cleaned)) or (
                        not CJK_RE.search(cleaned) and not KANA_RE.search(cleaned) and re.search(r'[A-Za-z]{4,}\s+[A-Za-z]{3,}', cleaned)
                    ):
                        reason = "untranslated_en"
                if reason:
                    ja_todo[k] = {"zh_cn": zh[k], "en_us": ev, "cur_ja": jv or "", "reason": reason}
            with open(os.path.join(WORK_DIR, "todo_academy_ja_jp.json"), "w", encoding="utf-8") as f:
                json.dump(ja_todo, f, ensure_ascii=False, indent=2)

            tw_todo = OrderedDict()
            for k in en:
                ev = str(en[k])
                tv = tw.get(k)
                reason = None
                if tv is None:
                    reason = "missing"
                elif fmt_sig(str(tv)) != fmt_sig(ev):
                    reason = "fmt"
                else:
                    simp = sorted(set(str(tv)) & TW_SIMP_ONLY)
                    bws = [bw for bw in TW_BAD_WORDS if bw in str(tv)]
                    if simp or bws:
                        reason = f"fix:{''.join(simp)}|{','.join(bws)}"
                if reason:
                    tw_todo[k] = {"zh_cn": zh[k], "en_us": ev, "cur_tw": tv or "", "reason": reason}
            with open(os.path.join(WORK_DIR, "todo_academy_zh_tw.json"), "w", encoding="utf-8") as f:
                json.dump(tw_todo, f, ensure_ascii=False, indent=2)

            # Split academy fr_fr into 4 balanced chunks (~1148 keys each)
            ac_keys = list(en.keys())
            for i in range(4):
                chunk_keys = ac_keys[i * 1150 : (i + 1) * 1150]
                chunk = OrderedDict((k, {"zh_cn": zh[k], "en_us": en[k], "ja_jp": ja.get(k, "")}) for k in chunk_keys)
                with open(os.path.join(WORK_DIR, f"ref_academy_fr_part{i+1}.json"), "w", encoding="utf-8") as f:
                    json.dump(chunk, f, ensure_ascii=False, indent=2)

            manifest["academy"]["todo_ja_jp"] = len(ja_todo)
            manifest["academy"]["todo_zh_tw"] = len(tw_todo)
            manifest["academy"]["fr_parts"] = [len(ac_keys[i * 1150 : (i + 1) * 1150]) for i in range(4)]

    with open(os.path.join(WORK_DIR, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    print(json.dumps(manifest, ensure_ascii=False, indent=2))

def cmd_validate(args: argparse.Namespace) -> None:
    target_ns = args.ns.split(",") if args.ns else sorted(list(discover_namespaces().keys()) + ["titanecology"])
    target_langs = args.langs.split(",") if args.langs else ["zh_cn", "en_us", "zh_tw", "ja_jp", "fr_fr"]
    all_errs: list[str] = []
    for ns in target_ns:
        langs = load_ns_langs(ns)
        ref_en, ref_zh = langs["en_us"], langs["zh_cn"]
        for lg in target_langs:
            if lg not in langs:
                all_errs.append(f"[{ns}.{lg}] FILE_MISSING")
                continue
            all_errs.extend(validate_pair(ns, lg, langs[lg], ref_en, ref_zh))
    print(f"VALIDATE checked ns={len(target_ns)} langs={target_langs} errors={len(all_errs)}")
    for e in all_errs[:args.limit]:
        print(" ", e)
    if len(all_errs) > args.limit:
        print(f"  ... ({len(all_errs) - args.limit} more)")
    sys.exit(1 if all_errs else 0)

def cmd_validate_file(args: argparse.Namespace) -> None:
    langs = load_ns_langs(args.ns)
    ref_en, ref_zh = langs["en_us"], langs["zh_cn"]
    obj = json.load(open(args.file, encoding="utf-8"), object_pairs_hook=OrderedDict)
    if args.partial:
        # Validate only present keys
        sub_en = {k: ref_en[k] for k in obj if k in ref_en}
        sub_zh = {k: ref_zh[k] for k in obj if k in ref_zh}
        errs = validate_pair(args.ns, args.lang, obj, sub_en, sub_zh)
    else:
        errs = validate_pair(args.ns, args.lang, obj, ref_en, ref_zh)
    print(f"VALIDATE_FILE {args.file} ({args.ns}.{args.lang}) keys={len(obj)} errors={len(errs)}")
    for e in errs[:60]:
        print(" ", e)
    sys.exit(1 if errs else 0)

def cmd_merge(args: argparse.Namespace) -> None:
    if args.ns == "titanecology":
        print("Use patch_titan_ecology_v7.py / replace_titan_ecology_assets.py for titanecology.", file=sys.stderr)
        sys.exit(2)
    ns_map = discover_namespaces()[args.ns]
    ref_en_path = ns_map["en_us"]
    out_path = os.path.join(os.path.dirname(ref_en_path), f"{args.lang}.json")
    ref_en = json.load(open(ref_en_path, encoding="utf-8"), object_pairs_hook=OrderedDict)
    ref_zh = json.load(open(ns_map["zh_cn"], encoding="utf-8"), object_pairs_hook=OrderedDict)
    existing = OrderedDict()
    if os.path.exists(out_path):
        existing = json.load(open(out_path, encoding="utf-8"), object_pairs_hook=OrderedDict)
    patch = json.load(open(args.file, encoding="utf-8"), object_pairs_hook=OrderedDict)
    for k, v in patch.items():
        if k not in ref_en:
            raise ValueError(f"Unknown key in patch: {k}")
        existing[k] = v
    # Write in en_us canonical key order for full parity & clean diffs
    ordered = OrderedDict((k, existing[k]) for k in ref_en if k in existing)
    if args.require_full:
        errs = validate_pair(args.ns, args.lang, ordered, ref_en, ref_zh)
        if errs:
            print(f"MERGE_REJECTED {len(errs)} errors:")
            for e in errs[:40]:
                print(" ", e)
            sys.exit(1)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(ordered, f, ensure_ascii=False, indent=2)
        f.write("\n")
    os.chmod(out_path, 0o644)
    print(f"MERGED {args.ns}.{args.lang}: {len(ordered)}/{len(ref_en)} keys -> {out_path}")

def main() -> None:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("export")
    pv = sub.add_parser("validate")
    pv.add_argument("--ns", default="")
    pv.add_argument("--langs", default="")
    pv.add_argument("--limit", type=int, default=80)
    pvf = sub.add_parser("validate-file")
    pvf.add_argument("--ns", required=True)
    pvf.add_argument("--lang", required=True)
    pvf.add_argument("--file", required=True)
    pvf.add_argument("--partial", action="store_true")
    pm = sub.add_parser("merge")
    pm.add_argument("--ns", required=True)
    pm.add_argument("--lang", required=True)
    pm.add_argument("--file", required=True)
    pm.add_argument("--require-full", action="store_true")
    args = ap.parse_args()
    {"export": cmd_export, "validate": cmd_validate, "validate-file": cmd_validate_file, "merge": cmd_merge}[args.cmd](args)

if __name__ == "__main__":
    main()
