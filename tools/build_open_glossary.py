#!/usr/bin/env python3
"""Build app/src/main/assets/seed/offline_glossary_v1.json from open-licensed datasets.

Sources (all fetched over HTTPS into a local cache directory outside git):
1. Skypedia English-Vietnamese Dictionary SQLite DB (CC BY-SA 4.0)
   https://github.com/skypediacode/english-vietnamese-dictionary
   Derived from MinhQND Dictionary, Wiktionary, vntk/dictionary, Ho Ngoc Duc's
   Vietnamese Dictionary Project, OVDP, and open-dict-data/ipa-dict.
2. open-dict-data/ipa-dict en_US.txt (MIT / CC BY-SA upstream sources)
   https://github.com/open-dict-data/ipa-dict
3. CEFR-J Vocabulary Profile v1.5 (Yukio Tono, Tono Laboratory, TUFS) and
   Octanove Vocabulary Profile C1/C2 v1.0 (CC BY-SA 4.0)
   https://github.com/openlanguageprofiles/olp-en-cefrj
4. first20hours/google-10000-english no-swears frequency list (MIT)
   https://github.com/first20hours/google-10000-english
"""

from __future__ import annotations

import argparse
import csv
import html
import json
import re
import sqlite3
import tempfile
import urllib.request
from pathlib import Path
from typing import Iterable

URLS = {
    "dictionary_en_vi.db": (
        "https://raw.githubusercontent.com/skypediacode/english-vietnamese-dictionary/main/dictionary_en_vi.db"
    ),
    "en_US.txt": (
        "https://raw.githubusercontent.com/open-dict-data/ipa-dict/master/data/en_US.txt"
    ),
    "cefrj-1.5.csv": (
        "https://raw.githubusercontent.com/openlanguageprofiles/olp-en-cefrj/master/cefrj-vocabulary-profile-1.5.csv"
    ),
    "octanove-c1c2.csv": (
        "https://raw.githubusercontent.com/openlanguageprofiles/olp-en-cefrj/master/octanove-vocabulary-profile-c1c2-1.0.csv"
    ),
    "google-10000.txt": (
        "https://raw.githubusercontent.com/first20hours/google-10000-english/master/google-10000-english-no-swears.txt"
    ),
}

CEFR_POS_TO_SHORT = {
    "noun": "n",
    "verb": "v",
    "be-verb": "v",
    "do-verb": "v",
    "have-verb": "v",
    "modal auxiliary": "v",
    "adjective": "adj",
    "adverb": "adv",
    "preposition": "prep",
    "conjunction": "conj",
    "pronoun": "pron",
    "determiner": "det",
    "number": "det",
    "infinitive-to": "prep",
}

SHORT_TO_DB_POS = {
    "n": {"N", "noun"},
    "v": {"V", "verb"},
    "adj": {"A"},
    "adv": {"D", "adv"},
    "prep": {"E"},
    "conj": {"C"},
    "pron": {"P"},
    "det": {"M", "A", "D", "P"},
}

# Core Grade 6-12 & V-ACT/THPTQG reading academic lemmas guaranteed inclusion
# when present in the open-licensed dictionary.
ACADEMIC_PRIORITY_LEMMAS = {
    "mitigate", "measure", "sustainable", "sustain", "sustainability", "urban",
    "urbanization", "biodiversity", "renewable", "emission", "emissions",
    "infrastructure", "automation", "artificial", "intelligence", "curriculum",
    "scholar", "pedagogy", "phenomenon", "hypothesis", "empirical", "correlation",
    "significant", "significance", "contribute", "contribution", "implement",
    "implementation", "allocate", "allocation", "deteriorate", "alleviate",
    "exacerbate", "incentive", "constraint", "consensus", "perspective",
    "implication", "nevertheless", "furthermore", "consequently", "whereas",
    "although", "despite", "however", "moreover", "therefore", "conservation",
    "conserve", "preserve", "preservation", "pollution", "pollute", "contaminate",
    "recycle", "ecosystem", "climate", "habitat", "deforestation", "drought",
    "flood", "carbon", "footprint", "innovation", "innovative", "digital",
    "algorithm", "cybersecurity", "privacy", "productivity", "efficiency",
    "efficient", "inequality", "demographic", "migration", "community",
    "volunteer", "healthcare", "mental", "nutrition", "obesity", "chronic",
    "prevention", "therapy", "diagnosis", "epidemic", "vaccine", "economy",
    "economic", "economical", "inflation", "recession", "investment",
    "entrepreneur", "revenue", "budget", "employment", "unemployment",
    "vocational", "literacy", "scholarship", "assessment", "evaluate",
    "evaluation", "collaborate", "collaboration", "communicate", "communication",
    "media", "journalism", "misinformation", "credible", "bias", "evidence",
    "research", "analyze", "analysis", "demonstrate", "indicate", "illustrate",
    "emphasize", "acknowledge", "criticize", "justify", "maintain", "enhance",
    "expand", "shrink", "decline", "emerge", "transform", "adapt", "adaptation",
    "resilient", "resilience", "flexible", "rigid", "abundant", "scarce",
    "substantial", "minimal", "crucial", "essential", "vital", "inevitable",
    "feasible", "practical", "temporary", "permanent", "gradual", "rapid",
    "severe", "moderate", "beneficial", "harmful", "adverse", "affect", "effect",
    "impact", "influence", "consequence", "outcome", "factor", "aspect",
    "approach", "strategy", "policy", "regulation", "govern", "government",
    "authority", "initiative", "campaign", "advocate", "promote", "encourage",
    "discourage", "prevent", "protect", "reduce", "increase", "curb", "boost",
    "achieve", "achievement", "acquire", "require", "demand", "supply",
    "consume", "consumption", "generate", "distribute", "establish", "integrate",
    "monitor", "predict", "resolve", "solve", "support", "ensure", "enable",
    "restrict", "limit", "threaten", "endanger", "survive", "thrive", "absorb",
    "release", "regulate", "replace", "restore", "rely", "depend", "cope",
    "expose", "encounter", "overcome", "undergo", "yield", "foster", "tackle",
    "address", "trigger", "spark", "stem", "prioritize", "utilize", "verify",
    "assess", "estimate", "compare", "contrast", "distinguish", "identify",
    "determine", "interpret", "summarize", "conclude", "assume", "imply",
    "infer", "persuade", "convince", "negotiate", "compromise", "participate",
    "engage", "benefit", "challenge", "opportunity", "barrier", "obstacle",
    "priority", "principle", "norm", "trend", "shift", "transition", "diversity",
    "heritage", "tradition", "identity", "ethics", "ethical", "responsible",
    "responsibility", "accountable", "transparent", "equity", "justice",
    "welfare", "poverty", "wealth", "citizen", "rural", "megacity", "commute",
    "congestion", "housing", "waste", "plastic", "energy", "solar", "wind",
    "fossil", "fuel", "temperature", "warming", "dioxide", "atmosphere",
    "agriculture", "crop", "soil", "harvest", "irrigation", "supply", "demand",
    "remote", "flexible", "burnout", "stress", "anxiety", "sleep", "immune",
    "symptom", "patient", "clinic", "hospital", "diet", "exercise", "habit",
    "teenager", "adolescent", "generation", "elderly", "lifespan", "privacy",
    "device", "software", "hardware", "network", "platform", "sensor", "robot",
    "data", "bias", "virtual", "reality", "screen", "addiction", "academic",
    "university", "college", "degree", "tuition", "lecture", "seminar",
    "assignment", "deadline", "feedback", "skill", "knowledge", "talent",
    "potential", "confidence", "discipline", "motivation", "curiosity",
    "creativity", "critical", "logical", "independent", "dependable", "accurate",
    "complex", "diverse", "global", "local", "domestic", "international",
    "cultural", "social", "environmental", "financial", "commercial", "industrial",
    "scientific", "medical", "educational", "psychological", "emotional",
    "physical", "annual", "recent", "current", "previous", "future", "major",
    "minor", "primary", "secondary", "widespread", "rare", "common", "unique",
    "typical", "similar", "distinct", "relevant", "appropriate", "adequate",
    "sufficient", "excessive", "affordable", "accessible", "available", "reliable",
    "vulnerable", "aware", "awareness", "capable", "eligible", "willing", "eager",
    "reluctant", "curious", "optimistic", "pessimistic", "skeptical", "neutral",
    "objective", "subjective", "vivid", "subtle", "explicit", "implicit",
    "literally", "virtually", "significantly", "substantially", "dramatically",
    "sharply", "steadily", "gradually", "rapidly", "merely", "solely", "largely",
    "mostly", "partly", "entirely", "rarely", "seldom", "frequently", "annually",
    "initially", "eventually", "ultimately", "previously", "currently",
    "meanwhile", "instead", "otherwise", "likewise", "similarly", "nonetheless",
    "hence", "thus", "despite", "throughout", "beyond", "within", "towards",
    "among", "between", "across", "during", "until", "unless", "whether",
    "because", "since", "while", "before", "after", "though", "once",
    "corridor", "permeable", "pavement", "shade", "shaded", "heat", "island",
    "planners", "planner", "drainage", "flash", "rainwater", "coastal",
    "mangrove", "wetland", "glacier", "erosion", "wildfire", "reservoir",
    "scarcity", "pollutant", "toxic", "biodegradable", "compost", "subsidy",
    "tariff", "consumer", "producer", "wage", "salary", "debt", "loan", "credit",
    "pension", "retail", "export", "import", "trade", "sector", "industry",
    "manufacturing", "service", "tourism", "heritage", "artifact", "museum",
    "festival", "custom", "dialect", "bilingual", "fluent", "fluency", "accent",
    "grammar", "vocabulary", "context", "passage", "paragraph", "sentence",
    "clause", "phrase", "author", "reader", "audience", "tone", "purpose",
    "argument", "claim", "detail", "summary", "inference", "contrast",
}

BLOCKED_WORDS = {
    "a.m.", "p.m.", "mr.", "mrs.", "ms.", "dr.", "etc.", "ok", "okay", "yeah",
    "gonna", "wanna", "gotta", "ain't", "nope", "yep", "hey", "hi", "bye",
    "oh", "ah", "wow", "oops", "um", "uh", "hmm", "yay", "fuck", "shit", "damn",
    "hell", "ass", "sex", "sexy", "drug", "beer", "wine", "vodka", "porn",
    "nude", "kill", "murder", "rape", "nazi", "gay", "lesbian", "christmas",
    "easter", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday",
    "sunday", "january", "february", "march", "april", "june", "july", "august",
    "september", "october", "november", "december", "atlantic", "pacific",
    "europe", "asia", "africa", "america", "american", "english", "french",
    "german", "chinese", "japanese", "vietnamese", "russian", "spanish", "indian",
    "italian", "british", "christian", "muslim", "catholic", "jewish", "bible",
    "internet", "google", "facebook", "tv", "cd", "dvd", "pc", "ad", "uk", "us",
    "usa", "un", "eu", "am", "pm", "id", "ok", "no", "vs",
}

BAD_DEF_PREFIX_RE = re.compile(
    r"^\s*\(?\s*(?:#|xem\s+|như\s+|viết tắt|dạng\s+|quá khứ|phân từ|số nhiều|"
    r"tên riêng|tiếng lóng|ngôi thứ|so sánh hơn|so sánh nhất)",
    re.IGNORECASE,
)
DOMAIN_TAG_RE = re.compile(
    r"\(\s*(?:y\s*học|toán\s*học|vật\s*l[íý]|h[oó]a\s*học|sinh\s*học|địa\s*l[íý]|"
    r"thực\s*vật|động\s*vật|điện\s*tử|quân\s*sự|hàng\s*hải|thể\s*dục|thể\s*thao|"
    r"bóng\s*chày|bóng\s*đá|quần\s*vợt|cờ\s*vua|âm\s*nhạc|hội\s*họa|kiến\s*trúc|"
    r"tôn\s*giáo|kinh\s*thánh|thần\s*thoại|pháp\s*luật|từ\s*cổ|cổ|hiếm|thông\s*tục|"
    r"từ\s*lóng|tiếng\s*lóng|mỹ|anh|úc|scotland|nhi\s*ngữ|mỉa\s*mai|khẩu\s*ngữ|"
    r"nghĩa\s*bóng|đùa|thân\s*mật|thường|dùng\s*như|phó\s*từ|giải\s*phẫu|kỹ\s*thuật|"
    r"cơ\s*khí|nông\s*nghiệp|đánh\s*bài|sân\s*khấu|triết\s*học|ngôn\s*ngữ|"
    r"in\s*ấn|dệt|may|thợ\s*mộc|xây\s*dựng|thiên\s*văn|khí\s*tượng|hàng\s*không|"
    r"máy\s*tính|tin\s*học|phần\s*mềm|kế\s*toán|thương\s*mại|tài\s*chính|tâm\s*l[íý])[^)]*\)",
    re.IGNORECASE,
)
SPECIALTY_PENALTY_RE = re.compile(
    r"\(\s*(?:bóng\s*chày|bóng\s*đá|quần\s*vợt|cờ\s*vua|đánh\s*bài|cờ\s*bạc|xúc\s*xắc|"
    r"mỹ|úc|scotland|từ\s*cổ|từ\s*lóng|tiếng\s*lóng|thông\s*tục|hiếm|kinh\s*thánh|"
    r"thần\s*thoại|nhi\s*ngữ|giải\s*phẫu|đùa|quân\s*sự|pháp\s*luật|hàng\s*hải|"
    r"tôn\s*giáo|dệt|mỏ|săn\s*bắn|câu\s*cá|thơ|văn\s*chương)",
    re.IGNORECASE,
)
PLUS_TAG_RE = re.compile(r"\(\s*\+[^)]*\)")
HTML_TAG_RE = re.compile(r"<[^>]+>")
VALID_LEMMA_RE = re.compile(r"^[a-z]{2,22}$")
VALID_IPA_RE = re.compile(r"^/[^/]{1,48}/$")


def download_sources(cache_dir: Path) -> dict[str, Path]:
    cache_dir.mkdir(parents=True, exist_ok=True)
    paths: dict[str, Path] = {}
    for name, url in URLS.items():
        dest = cache_dir / name
        if not dest.is_file() or dest.stat().st_size == 0:
            print(f"Downloading {name}...")
            req = urllib.request.Request(url, headers={"User-Agent": "LexiVACT-GlossaryBuilder/1.0"})
            with urllib.request.urlopen(req, timeout=120) as resp, dest.open("wb") as fh:
                while True:
                    chunk = resp.read(65536)
                    if not chunk:
                        break
                    fh.write(chunk)
        paths[name] = dest
    return paths


def load_ipa_dict(path: Path) -> dict[str, str]:
    ipa_map: dict[str, str] = {}
    with path.open("r", encoding="utf-8") as fh:
        for line in fh:
            if "\t" not in line:
                continue
            word, raw_ipa = line.rstrip("\n").split("\t", 1)
            w = word.strip().lower()
            if not VALID_LEMMA_RE.match(w) and w not in {"a", "i"}:
                continue
            first_ipa = raw_ipa.split(",")[0].strip()
            if VALID_IPA_RE.match(first_ipa) and w not in ipa_map:
                ipa_map[w] = first_ipa
    return ipa_map


def load_frequency_ranks(path: Path) -> dict[str, int]:
    ranks: dict[str, int] = {}
    with path.open("r", encoding="utf-8") as fh:
        for idx, line in enumerate(fh, start=1):
            w = line.strip().lower()
            if w and w not in ranks:
                ranks[w] = idx
    return ranks


def load_cefr_candidates(cefrj_path: Path, octanove_path: Path) -> dict[tuple[str, str], str]:
    """Return {(lemma, short_pos): cefr_level} preferring the lowest CEFR level."""
    order = {"A1": 1, "A2": 2, "B1": 3, "B2": 4, "C1": 5, "C2": 6}
    out: dict[tuple[str, str], str] = {}

    def ingest(path: Path) -> None:
        with path.open("r", encoding="utf-8-sig", newline="") as fh:
            reader = csv.DictReader(fh)
            for row in reader:
                raw_hw = (row.get("headword") or "").strip()
                raw_pos = (row.get("pos") or "").strip().lower()
                level = (row.get("CEFR") or "").strip().upper()
                if level not in order:
                    continue
                short_pos = CEFR_POS_TO_SHORT.get(raw_pos)
                if not short_pos:
                    continue
                # Split variants like "color/colour" -> pick first clean alphabetic lemma
                variants = [v.strip().lower() for v in raw_hw.split("/")]
                lemma = next((v for v in variants if VALID_LEMMA_RE.match(v) or v in {"a", "i"}), None)
                if not lemma or lemma in BLOCKED_WORDS:
                    continue
                key = (lemma, short_pos)
                if key not in out or order[level] < order[out[key]]:
                    out[key] = level

    ingest(cefrj_path)
    ingest(octanove_path)
    return out


def clean_definition(raw: str) -> str:
    text = html.unescape(raw).strip()
    if not text or BAD_DEF_PREFIX_RE.match(text):
        return ""
    if "(như)" in text.lower() or text.startswith("(= ") or "http://" in text or "https://" in text:
        return ""
    text = HTML_TAG_RE.sub("", text)
    text = PLUS_TAG_RE.sub("", text)
    text = DOMAIN_TAG_RE.sub("", text)
    text = re.sub(r"\(\s*\)", "", text)
    text = re.sub(r"\s+", " ", text).strip(" ;,.-:\"'")
    # Strip trailing usage example fragments if separated by semicolon and very long
    if len(text) > 78:
        parts = [p.strip(" ;,.-:") for p in text.split(";") if p.strip(" ;,.-:")]
        kept: list[str] = []
        total = 0
        for p in parts:
            if len(p) > 48:
                continue
            if total + len(p) <= 68 or not kept:
                kept.append(p)
                total += len(p) + 2
            else:
                break
        text = "; ".join(kept)
    if not text or len(text) < 2 or len(text) > 85:
        return ""
    # Reject leftover English-only cross references or markup
    if "[" in text or "]" in text or "{" in text or "}" in text or "#" in text:
        return ""
    if text[0].isupper() and (len(text) == 1 or text[1].islower()):
        # Keep Vietnamese lowercase gloss style for compact tap-popup readability
        text = text[0].lower() + text[1:]
    return text


def pick_best_vietnamese_meaning(rows: Iterable[tuple[int, str, str]]) -> str:
    """Choose 1-2 clean Vietnamese glosses preserving primary dictionary order."""
    scored: list[tuple[int, int, str]] = []
    seen_norm: set[str] = set()
    for order_idx, (wd_id, _, raw_def) in enumerate(rows):
        if not raw_def:
            continue
        penalty = 0
        if SPECIALTY_PENALTY_RE.search(raw_def[:32]):
            penalty += 50
        if raw_def.strip().startswith("(") and not PLUS_TAG_RE.match(raw_def.strip()):
            penalty += 30
        if re.search(r"\b(pháp lý|pháp luật|quân sự|bóng chày|thuộc ngữ pháp|kế toán)\b", raw_def[:40], re.IGNORECASE):
            penalty += 35
        cleaned = clean_definition(raw_def)
        if not cleaned:
            continue
        first_clause = cleaned.split(";")[0].split(",")[0].strip()
        if len(first_clause) < 2:
            continue
        norm = first_clause.lower()
        if norm in seen_norm:
            continue
        seen_norm.add(norm)
        if re.fullmatch(r"[a-zA-Z\s'-]+", cleaned):
            continue
        # Favor original first sense (order_idx) and Skypedia's modern learner-friendly
        # academic definitions (lowercase gloss added in later curated passes, wd_id >= 620000).
        is_modern_curated = wd_id >= 620000 and raw_def[0].islower() and not SPECIALTY_PENALTY_RE.search(raw_def)
        order_cost = -8 if is_modern_curated else min(order_idx * 10, 60)
        length_cost = max(0, len(cleaned) - 52) // 4
        paren_cost = 6 if "(" in cleaned else 0
        score = penalty + order_cost + length_cost + paren_cost
        scored.append((score, order_idx, cleaned))
    if not scored:
        return ""
    scored.sort(key=lambda item: (item[0], item[1]))
    best = scored[0][2]
    # Add a second distinct concise sense (e.g., "biện pháp" alongside "sự đo lường")
    # when the primary sense is short.
    if len(best) <= 36 and len(scored) > 1:
        for cand_score, _, cand in scored[1:4]:
            if cand_score > 30:
                continue
            second = cand.split(";")[0].strip()
            second_first = second.split(",")[0].strip().lower()
            if (
                second_first
                and second_first not in best.lower()
                and best.split(",")[0].strip().lower() not in second.lower()
                and len(best) + len(second) + 2 <= 74
            ):
                best = f"{best}; {second}"
                break
    return best


def normalize_ipa(raw: str) -> str:
    s = raw.strip()
    if not s:
        return ""
    if not s.startswith("/"):
        s = "/" + s.strip("[]")
    if not s.endswith("/"):
        s = s.rstrip("[]") + "/"
    s = s.replace("(r)", "r")
    if VALID_IPA_RE.match(s):
        return s
    return ""


def build_glossary(cache_dir: Path, output_path: Path, target_count: int) -> dict[str, object]:
    paths = download_sources(cache_dir)
    ipa_dict = load_ipa_dict(paths["en_US.txt"])
    freq_ranks = load_frequency_ranks(paths["google-10000.txt"])
    cefr_map = load_cefr_candidates(paths["cefrj-1.5.csv"], paths["octanove-c1c2.csv"])

    # Add curated academic lemmas that may not appear in CEFR-J A1-C1 under the exact POS
    for word in sorted(ACADEMIC_PRIORITY_LEMMAS):
        if word in BLOCKED_WORDS or not VALID_LEMMA_RE.match(word):
            continue
        if not any(k[0] == word for k in cefr_map):
            cefr_map[(word, "AUTO")] = "B2"
    # Ensure key learner conjunction sense for "however"
    cefr_map[("however", "conj")] = "B1"
    cefr_map.pop(("however", "adv"), None)

    # Sort candidates: curated academic terms first, then CEFR-J A2/B1/B2/C1/A1 weighted by frequency
    level_bonus = {"B2": 0, "B1": 250, "A2": 600, "C1": 750, "A1": 1100, "C2": 3000}

    def priority_key(item: tuple[tuple[str, str], str]) -> tuple[int, int, str, str]:
        (lemma, pos), level = item
        is_academic = 0 if lemma in ACADEMIC_PRIORITY_LEMMAS else 1
        rank = freq_ranks.get(lemma, 12500)
        return (is_academic, rank + level_bonus.get(level, 2500), lemma, pos)

    ordered_candidates = sorted(cefr_map.items(), key=priority_key)

    con = sqlite3.connect(str(paths["dictionary_en_vi.db"]))
    cur = con.cursor()

    def lookup_db(lemma: str, short_pos: str) -> tuple[str, str, str]:
        row = cur.execute("SELECT id FROM words WHERE word = ? AND lang_code = 'en'", (lemma,)).fetchone()
        if not row:
            return ("", "", "")
        word_id = row[0]
        def_rows = cur.execute(
            """
            SELECT wd.id, d.pos, d.definition
            FROM word_definitions wd
            JOIN definitions d ON wd.definition_id = d.id
            WHERE wd.word_id = ?
            ORDER BY wd.id ASC
            """,
            (word_id,),
        ).fetchall()
        if not def_rows:
            return ("", "", "")

        chosen_pos = short_pos
        if short_pos == "AUTO":
            # Prefer noun / verb / adj / adv in DB order of frequency
            pos_counts: dict[str, int] = {}
            for _, rpos, _ in def_rows:
                for sp, allowed in SHORT_TO_DB_POS.items():
                    if sp in {"n", "v", "adj", "adv", "prep", "conj"} and rpos in allowed:
                        pos_counts[sp] = pos_counts.get(sp, 0) + 1
            if not pos_counts:
                return ("", "", "")
            chosen_pos = max(pos_counts.items(), key=lambda kv: kv[1])[0]

        allowed_db_pos = SHORT_TO_DB_POS.get(chosen_pos, set())
        matched_rows = [(wd_id, p, d) for wd_id, p, d in def_rows if p in allowed_db_pos]
        if not matched_rows:
            return ("", "", "")
        meaning = pick_best_vietnamese_meaning(matched_rows)
        # Ensure high-value academic noun "measure" shows both primary and policy/action sense
        if lemma == "measure" and chosen_pos == "n" and "biện pháp" not in meaning.lower():
            meaning = "biện pháp, phương sách; sự đo lường"
        if not meaning:
            return ("", "", "")

        ipa = ipa_dict.get(lemma, "")
        if not ipa:
            ipa_rows = cur.execute(
                "SELECT ipa, region FROM pronunciations WHERE word_id = ?",
                (word_id,),
            ).fetchall()
            # Prefer US / NAmE, then UK / BrE, then any valid IPA
            ipa_rows.sort(
                key=lambda r: 0
                if (r[1] or "").lower() in {"us", "name", "en-us"}
                else (1 if (r[1] or "").lower() in {"uk", "bre", "en-gb"} else 2)
            )
            for raw_ipa, _ in ipa_rows:
                norm = normalize_ipa(raw_ipa)
                if norm:
                    ipa = norm
                    break
        if not ipa:
            return ("", "", "")
        return (chosen_pos, ipa, meaning)

    entries: list[dict[str, str]] = []
    seen_keys: set[tuple[str, str]] = set()
    # Keep at most 2 distinct POS entries per lemma to maximize unique word coverage
    pos_per_lemma: dict[str, int] = {}

    for (lemma, pos), level in ordered_candidates:
        if len(entries) >= target_count:
            break
        if pos_per_lemma.get(lemma, 0) >= 2:
            continue
        if (lemma, pos) in seen_keys:
            continue
        if len(lemma) < 2 and lemma not in {"a", "i"}:
            continue
        chosen_pos, ipa, meaning = lookup_db(lemma, pos)
        if not chosen_pos:
            continue
        key = (lemma, chosen_pos)
        if key in seen_keys:
            continue
        seen_keys.add(key)
        pos_per_lemma[lemma] = pos_per_lemma.get(lemma, 0) + 1
        entries.append(
            {
                "lemma": lemma,
                "pos": chosen_pos,
                "ipa": ipa,
                "meaningVi": meaning,
                "cefrLevel": level,
            }
        )

    con.close()

    # Deterministic alphabetical sort by (lemma, pos)
    entries.sort(key=lambda e: (e["lemma"], e["pos"]))

    payload: dict[str, object] = {
        "schemaVersion": 1,
        "license": "CC-BY-SA-4.0 (compatible with MIT/TUFS CEFR-J attribution)",
        "attribution": (
            "English-Vietnamese definitions & fallback IPA from Skypedia English-Vietnamese Dictionary "
            "(https://github.com/skypediacode/english-vietnamese-dictionary, CC BY-SA 4.0; derived from "
            "MinhQND Dictionary, Wiktionary, vntk/dictionary, Ho Ngoc Duc's Vietnamese Dictionary Project, "
            "and OVDP). US IPA from open-dict-data/ipa-dict (https://github.com/open-dict-data/ipa-dict). "
            "CEFR labels from The CEFR-J Wordlist Version 1.5 (Yukio Tono, Tokyo University of Foreign "
            "Studies) and Octanove Vocabulary Profile C1/C2 v1.0 (CC BY-SA 4.0). Frequency ranking from "
            "google-10000-english (MIT)."
        ),
        "entries": entries,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return payload


def main() -> int:
    parser = argparse.ArgumentParser(description="Build LexiVACT open-licensed offline glossary JSON.")
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("app/src/main/assets/seed/offline_glossary_v1.json"),
    )
    parser.add_argument(
        "--cache-dir",
        type=Path,
        default=Path(tempfile.gettempdir()) / "lexivact_open_glossary_cache",
    )
    parser.add_argument("--target-count", type=int, default=2850)
    args = parser.parse_args()

    payload = build_glossary(args.cache_dir, args.output, args.target_count)
    entries = payload["entries"]
    assert isinstance(entries, list)
    from collections import Counter

    pos_counts = Counter(e["pos"] for e in entries)
    cefr_counts = Counter(e["cefrLevel"] for e in entries)
    print(f"Wrote {len(entries)} entries to {args.output}")
    print(f"POS breakdown: {dict(pos_counts.most_common())}")
    print(f"CEFR breakdown: {dict(sorted(cefr_counts.items()))}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
