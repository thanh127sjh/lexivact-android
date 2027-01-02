#!/usr/bin/env python3
"""Build-time validator for LexiVACT seed assets (mirroring PackSchemaV1.kt)."""

from __future__ import annotations

import argparse
import json
import re
import sys
import tempfile
from collections import Counter
from pathlib import Path
from typing import Any

SUPPORTED_SCHEMA_VERSION = 1
CLOZE_PLACEHOLDER = "____"
EXAM_PHASES = {"VACT", "THPTQG", "SHARED"}
QUESTION_TYPES = {
    "VACT_WORD_CHOICE",
    "VACT_ERROR_ID",
    "VACT_CLOSEST_MEANING",
    "VACT_READING",
    "THPT_AD_CLOZE",
    "THPT_LEAFLET_CLOZE",
    "THPT_ORDERING",
    "THPT_CLAUSE_INSERT",
    "THPT_READING",
}
SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?])\s+")

MANIFEST_KEYS = {"schemaVersion", "seedVersion", "glossaryFile", "packs"}
PACK_REF_KEYS = {"packId", "fileName", "phase", "sha256"}
GLOSSARY_KEYS = {"schemaVersion", "license", "attribution", "entries"}
GLOSSARY_ENTRY_KEYS = {"lemma", "pos", "ipa", "meaningVi", "cefrLevel"}
PACK_KEYS = {
    "schemaVersion",
    "packId",
    "title",
    "phase",
    "vocab",
    "grammarModules",
    "passages",
    "questions",
    "mockExams",
}
VOCAB_KEYS = {
    "id",
    "word",
    "pos",
    "ipa",
    "meaningVi",
    "theme",
    "cefrLevel",
    "wordFamily",
    "collocations",
    "synonyms",
    "antonyms",
    "clozeSentence",
    "clozeAnswer",
    "exampleVi",
    "spellingTrapNote",
}
TRAP_ROW_KEYS = {
    "signal",
    "commonMistake",
    "reason",
    "rule",
    "contrastExample",
    "selfCheck",
}
GRAMMAR_MODULE_KEYS = {
    "id",
    "orderIndex",
    "title",
    "coreIdeaVi",
    "formulaAndSignals",
    "trapMatrix",
    "starterQuestionCount",
    "advancedQuestionCount",
    "phase",
}
PASSAGE_KEYS = {
    "id",
    "title",
    "phase",
    "cefrLevel",
    "textType",
    "paragraphs",
    "sentences",
    "wordCount",
}
QUESTION_KEYS = {
    "id",
    "type",
    "phase",
    "moduleId",
    "passageId",
    "difficulty",
    "prompt",
    "segments",
    "options",
    "correctIndex",
    "optionExplanations",
    "trapTag",
    "evidenceSentenceIdx",
    "sourceLabel",
}
MOCK_EXAM_KEYS = {
    "id",
    "title",
    "phase",
    "durationMinutes",
    "questionIds",
    "description",
}


def _is_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def _is_non_blank(value: Any) -> bool:
    return isinstance(value, str) and value.strip() != ""


def _check_allowed_keys(obj: dict[str, Any], allowed: set[str], ctx: str, errors: list[str]) -> None:
    extra = sorted(set(obj.keys()) - allowed)
    if extra:
        errors.append(f"{ctx}: trường không được phép (unknown keys): {', '.join(extra)}")


def _check_str_list(value: Any, ctx: str, errors: list[str], allow_empty: bool = True) -> list[str]:
    if not isinstance(value, list):
        errors.append(f"{ctx}: phải là danh sách chuỗi")
        return []
    if not allow_empty and not value:
        errors.append(f"{ctx}: danh sách không được trống")
        return []
    for idx, item in enumerate(value):
        if not _is_non_blank(item):
            errors.append(f"{ctx}[{idx}]: chuỗi trống hoặc không hợp lệ")
    return value


def resolve_sentences(passage: dict[str, Any]) -> list[str]:
    explicit = passage.get("sentences")
    if isinstance(explicit, list) and explicit:
        return [s for s in explicit if isinstance(s, str)]
    paragraphs = passage.get("paragraphs")
    if not isinstance(paragraphs, list):
        return []
    result: list[str] = []
    for paragraph in paragraphs:
        if isinstance(paragraph, str):
            parts = [p.strip() for p in SENTENCE_SPLIT_RE.split(paragraph.strip()) if p.strip()]
            result.extend(parts)
    return result


def load_json_file(path: Path, errors: list[str]) -> dict[str, Any] | None:
    if not path.is_file():
        errors.append(f"{path}: không tìm thấy file")
        return None
    try:
        raw = path.read_text(encoding="utf-8")
    except Exception as exc:  # noqa: BLE001
        errors.append(f"{path}: lỗi đọc UTF-8: {exc}")
        return None
    if raw.startswith("\ufeff"):
        errors.append(f"{path}: file seed không được chứa UTF-8 BOM")
        return None
    stripped = raw.lstrip()
    if stripped.startswith("```"):
        errors.append(f"{path}: file seed không được bọc markdown fence ```")
        return None
    try:
        data = json.loads(raw)
    except json.JSONDecodeError as exc:
        errors.append(f"{path}: JSON không hợp lệ: {exc}")
        return None
    if not isinstance(data, dict):
        errors.append(f"{path}: JSON gốc phải là object")
        return None
    return data


def validate_glossary_data(data: dict[str, Any], label: str, errors: list[str]) -> int:
    _check_allowed_keys(data, GLOSSARY_KEYS, label, errors)
    schema_version = data.get("schemaVersion", SUPPORTED_SCHEMA_VERSION)
    if not _is_int(schema_version) or schema_version != SUPPORTED_SCHEMA_VERSION:
        errors.append(f"{label}: schemaVersion không được hỗ trợ ({schema_version})")
    if not _is_non_blank(data.get("license")):
        errors.append(f"{label}: thiếu license")
    if not _is_non_blank(data.get("attribution")):
        errors.append(f"{label}: thiếu attribution")
    entries = data.get("entries")
    if not isinstance(entries, list) or not entries:
        errors.append(f"{label}: entries phải là danh sách không trống")
        return 0
    seen: set[tuple[str, str]] = set()
    for idx, entry in enumerate(entries):
        ectx = f"{label}.entries[{idx}]"
        if not isinstance(entry, dict):
            errors.append(f"{ectx}: phải là object")
            continue
        _check_allowed_keys(entry, GLOSSARY_ENTRY_KEYS, ectx, errors)
        for req in ("lemma", "pos", "ipa", "meaningVi"):
            if not _is_non_blank(entry.get(req)):
                errors.append(f"{ectx}: thiếu {req}")
        if "cefrLevel" in entry and not isinstance(entry["cefrLevel"], str):
            errors.append(f"{ectx}.cefrLevel: phải là chuỗi")
        lemma = entry.get("lemma", "")
        pos = entry.get("pos", "")
        if isinstance(lemma, str) and isinstance(pos, str) and lemma.strip() and pos.strip():
            key = (lemma.strip().lower(), pos.strip().lower())
            if key in seen:
                errors.append(f"{ectx}: phát hiện trùng mục từ glossary '{lemma}' ({pos})")
            else:
                seen.add(key)
    return len(entries)


def validate_manifest_data(data: dict[str, Any], label: str, errors: list[str]) -> list[dict[str, Any]]:
    _check_allowed_keys(data, MANIFEST_KEYS, label, errors)
    schema_version = data.get("schemaVersion", SUPPORTED_SCHEMA_VERSION)
    if not _is_int(schema_version) or schema_version != SUPPORTED_SCHEMA_VERSION:
        errors.append(f"{label}: schemaVersion không được hỗ trợ ({schema_version})")
    seed_version = data.get("seedVersion")
    if not _is_int(seed_version) or seed_version < 1:
        errors.append(f"{label}: seedVersion phải là số nguyên >= 1")
    glossary_file = data.get("glossaryFile", "offline_glossary_v1.json")
    if not _is_non_blank(glossary_file):
        errors.append(f"{label}: glossaryFile không được trống")
    packs = data.get("packs")
    if not isinstance(packs, list):
        errors.append(f"{label}: packs phải là danh sách")
        return []
    seen_pack_ids: set[str] = set()
    seen_files: set[str] = set()
    valid_refs: list[dict[str, Any]] = []
    for idx, ref in enumerate(packs):
        rctx = f"{label}.packs[{idx}]"
        if not isinstance(ref, dict):
            errors.append(f"{rctx}: phải là object")
            continue
        _check_allowed_keys(ref, PACK_REF_KEYS, rctx, errors)
        pid = ref.get("packId")
        fname = ref.get("fileName")
        phase = ref.get("phase", "SHARED")
        if not _is_non_blank(pid):
            errors.append(f"{rctx}: thiếu packId")
        elif pid in seen_pack_ids:
            errors.append(f"{rctx}: trùng packId '{pid}' trong manifest")
        else:
            seen_pack_ids.add(pid)
        if not _is_non_blank(fname):
            errors.append(f"{rctx}: thiếu fileName")
        elif fname in seen_files:
            errors.append(f"{rctx}: trùng fileName '{fname}' trong manifest")
        else:
            seen_files.add(fname)
        if phase not in EXAM_PHASES:
            errors.append(f"{rctx}: phase không hợp lệ ({phase})")
        if "sha256" in ref and not isinstance(ref["sha256"], str):
            errors.append(f"{rctx}.sha256: phải là chuỗi")
        valid_refs.append(ref)
    return valid_refs


def validate_mock_blueprint(
    mock: dict[str, Any],
    questions_by_id: dict[str, dict[str, Any]],
    label: str,
    errors: list[str],
) -> None:
    phase = mock.get("phase")
    q_ids = mock.get("questionIds", [])
    if not isinstance(q_ids, list):
        return
    resolved = [questions_by_id[qid] for qid in q_ids if isinstance(qid, str) and qid in questions_by_id]
    if len(resolved) != len(q_ids):
        return
    type_counts = Counter(q.get("type") for q in resolved)

    if phase == "VACT":
        expected_types = {
            "VACT_WORD_CHOICE": 5,
            "VACT_ERROR_ID": 5,
            "VACT_CLOSEST_MEANING": 5,
            "VACT_READING": 15,
        }
        if len(resolved) != 30:
            errors.append(f"{label}: đề V-ACT '{mock.get('id')}' phải có đúng 30 câu (hiện có {len(resolved)})")
        if dict(type_counts) != expected_types:
            errors.append(
                f"{label}: đề V-ACT '{mock.get('id')}' sai phân bổ dạng bài "
                f"(mong đợi {expected_types}, hiện có {dict(type_counts)})"
            )
        reading_passages = Counter(q.get("passageId") for q in resolved if q.get("type") == "VACT_READING")
        if None in reading_passages or sorted(reading_passages.values()) != [7, 8]:
            errors.append(
                f"{label}: đề V-ACT '{mock.get('id')}' phần đọc hiểu phải gồm 2 bài chia đúng 7+8 câu "
                f"(hiện có {dict(reading_passages)})"
            )
    elif phase == "THPTQG":
        expected_types = {
            "THPT_AD_CLOZE": 6,
            "THPT_LEAFLET_CLOZE": 6,
            "THPT_ORDERING": 5,
            "THPT_CLAUSE_INSERT": 5,
            "THPT_READING": 18,
        }
        if len(resolved) != 40:
            errors.append(f"{label}: đề THPTQG '{mock.get('id')}' phải có đúng 40 câu (hiện có {len(resolved)})")
        if dict(type_counts) != expected_types:
            errors.append(
                f"{label}: đề THPTQG '{mock.get('id')}' sai phân bổ dạng bài "
                f"(mong đợi {expected_types}, hiện có {dict(type_counts)})"
            )
        reading_passages = Counter(q.get("passageId") for q in resolved if q.get("type") == "THPT_READING")
        if None in reading_passages or sorted(reading_passages.values()) != [8, 10]:
            errors.append(
                f"{label}: đề THPTQG '{mock.get('id')}' phần đọc hiểu phải gồm 2 bài chia đúng 8+10 câu "
                f"(hiện có {dict(reading_passages)})"
            )


def validate_seed_dir(
    seed_dir: Path,
    *,
    expect_glossary_min: int | None = None,
    expect_grammar_modules: int | None = None,
    expect_grammar_questions_min: int | None = None,
    expect_vocab_min: int | None = None,
    expect_vact_passages_min: int | None = None,
    expect_thpt_passages_min: int | None = None,
    expect_vact_mocks: int | None = None,
    expect_thpt_mocks: int | None = None,
) -> tuple[list[str], dict[str, int]]:
    errors: list[str] = []
    stats: dict[str, int] = {
        "glossary_entries": 0,
        "packs": 0,
        "vocab": 0,
        "grammar_modules": 0,
        "grammar_drills": 0,
        "passages": 0,
        "standalone_vact_passages": 0,
        "standalone_thpt_passages": 0,
        "questions": 0,
        "vact_mocks": 0,
        "thpt_mocks": 0,
    }

    if not seed_dir.is_dir():
        return [f"{seed_dir}: không phải thư mục hợp lệ"], stats

    manifest_path = seed_dir / "manifest.json"
    manifest = load_json_file(manifest_path, errors)
    if manifest is None:
        return errors, stats

    pack_refs = validate_manifest_data(manifest, "manifest.json", errors)

    glossary_file = manifest.get("glossaryFile", "offline_glossary_v1.json")
    if _is_non_blank(glossary_file):
        glossary_path = seed_dir / glossary_file
        if glossary_path.is_file():
            gdata = load_json_file(glossary_path, errors)
            if gdata is not None:
                stats["glossary_entries"] = validate_glossary_data(gdata, glossary_file, errors)
        elif expect_glossary_min is not None:
            errors.append(f"{glossary_file}: không tìm thấy file từ điển offline")

    seen_pack_ids: set[str] = set()
    vocab_ids: set[str] = set()
    vocab_words: dict[tuple[str, str], str] = {}
    grammar_module_ids: set[str] = set()
    passages_by_id: dict[str, dict[str, Any]] = {}
    questions_by_id: dict[str, dict[str, Any]] = {}
    question_pack_map: dict[str, str] = {}
    passage_pack_map: dict[str, str] = {}
    mocks_list: list[tuple[str, dict[str, Any]]] = []
    mock_ids: set[str] = set()

    for ref in pack_refs:
        fname = ref.get("fileName")
        expected_pid = ref.get("packId")
        if not _is_non_blank(fname):
            continue
        pack_path = seed_dir / fname
        pdata = load_json_file(pack_path, errors)
        if pdata is None:
            continue
        stats["packs"] += 1
        _check_allowed_keys(pdata, PACK_KEYS, fname, errors)

        sv = pdata.get("schemaVersion", SUPPORTED_SCHEMA_VERSION)
        if not _is_int(sv) or sv != SUPPORTED_SCHEMA_VERSION:
            errors.append(f"{fname}: schemaVersion không được hỗ trợ ({sv})")
        pid = pdata.get("packId")
        if not _is_non_blank(pid):
            errors.append(f"{fname}: thiếu packId")
        else:
            if expected_pid and pid != expected_pid:
                errors.append(f"{fname}: packId '{pid}' không khớp manifest '{expected_pid}'")
            if pid in seen_pack_ids:
                errors.append(f"{fname}: phát hiện trùng packId '{pid}'")
            seen_pack_ids.add(pid)
        if not _is_non_blank(pdata.get("title")):
            errors.append(f"{fname}: thiếu title")
        if pdata.get("phase") not in EXAM_PHASES:
            errors.append(f"{fname}: phase không hợp lệ ({pdata.get('phase')})")

        # Vocab
        vocab_list = pdata.get("vocab", [])
        if not isinstance(vocab_list, list):
            errors.append(f"{fname}.vocab: phải là danh sách")
            vocab_list = []
        for idx, v in enumerate(vocab_list):
            vctx = f"{fname}.vocab[{idx}]"
            if not isinstance(v, dict):
                errors.append(f"{vctx}: phải là object")
                continue
            _check_allowed_keys(v, VOCAB_KEYS, vctx, errors)
            vid = v.get("id")
            if not _is_non_blank(vid):
                errors.append(f"{vctx}: thiếu id")
            elif vid in vocab_ids:
                errors.append(f"{vctx}: phát hiện trùng vocab.id '{vid}'")
            else:
                vocab_ids.add(vid)
            for req in ("word", "pos", "ipa", "meaningVi", "theme", "cefrLevel"):
                if not _is_non_blank(v.get(req)):
                    errors.append(f"{vctx} ({vid}): thiếu {req}")
            word = v.get("word")
            pos = v.get("pos")
            if _is_non_blank(word) and _is_non_blank(pos):
                norm_key = (word.strip().lower(), pos.strip().lower())
                if norm_key in vocab_words:
                    errors.append(
                        f"{vctx} ({vid}): phát hiện trùng từ vựng '{word}' ({pos}) với '{vocab_words[norm_key]}'"
                    )
                else:
                    vocab_words[norm_key] = str(vid)
            for list_field in ("wordFamily", "collocations", "synonyms", "antonyms"):
                if list_field in v:
                    _check_str_list(v[list_field], f"{vctx}.{list_field}", errors, allow_empty=True)
            for str_field in ("exampleVi", "spellingTrapNote"):
                if str_field in v and not isinstance(v[str_field], str):
                    errors.append(f"{vctx}.{str_field}: phải là chuỗi")
            cloze_sentence = v.get("clozeSentence")
            cloze_answer = v.get("clozeAnswer")
            if not isinstance(cloze_sentence, str) or CLOZE_PLACEHOLDER not in cloze_sentence:
                errors.append(f"{vctx} ({vid}): clozeSentence thiếu chỗ trống '{CLOZE_PLACEHOLDER}'")
            if not _is_non_blank(cloze_answer) or CLOZE_PLACEHOLDER in str(cloze_answer):
                errors.append(f"{vctx} ({vid}): clozeAnswer không hợp lệ")

        # Grammar modules
        gm_list = pdata.get("grammarModules", [])
        if not isinstance(gm_list, list):
            errors.append(f"{fname}.grammarModules: phải là danh sách")
            gm_list = []
        for idx, m in enumerate(gm_list):
            mctx = f"{fname}.grammarModules[{idx}]"
            if not isinstance(m, dict):
                errors.append(f"{mctx}: phải là object")
                continue
            _check_allowed_keys(m, GRAMMAR_MODULE_KEYS, mctx, errors)
            mid = m.get("id")
            if not _is_non_blank(mid):
                errors.append(f"{mctx}: thiếu id")
            elif mid in grammar_module_ids:
                errors.append(f"{mctx}: phát hiện trùng grammarModule.id '{mid}'")
            else:
                grammar_module_ids.add(mid)
            if not _is_int(m.get("orderIndex")) or m["orderIndex"] < 0:
                errors.append(f"{mctx} ({mid}): orderIndex phải là số nguyên >= 0")
            if not _is_non_blank(m.get("title")) or not _is_non_blank(m.get("coreIdeaVi")):
                errors.append(f"{mctx} ({mid}): thiếu title hoặc coreIdeaVi")
            if m.get("phase", "VACT") not in EXAM_PHASES:
                errors.append(f"{mctx} ({mid}): phase không hợp lệ")
            _check_str_list(m.get("formulaAndSignals"), f"{mctx}.formulaAndSignals", errors, allow_empty=False)
            for cnt_key in ("starterQuestionCount", "advancedQuestionCount"):
                if cnt_key in m and (not _is_int(m[cnt_key]) or m[cnt_key] < 0):
                    errors.append(f"{mctx}.{cnt_key}: phải là số nguyên >= 0")
            trap_matrix = m.get("trapMatrix")
            if not isinstance(trap_matrix, list) or not trap_matrix:
                errors.append(f"{mctx} ({mid}): trapMatrix phải có ít nhất 1 dòng")
            else:
                for ridx, row in enumerate(trap_matrix):
                    rctx = f"{mctx}.trapMatrix[{ridx}]"
                    if not isinstance(row, dict):
                        errors.append(f"{rctx}: phải là object")
                        continue
                    _check_allowed_keys(row, TRAP_ROW_KEYS, rctx, errors)
                    for col in TRAP_ROW_KEYS:
                        if not _is_non_blank(row.get(col)):
                            errors.append(f"{rctx}: thiếu cột '{col}'")

        # Passages
        passage_list = pdata.get("passages", [])
        if not isinstance(passage_list, list):
            errors.append(f"{fname}.passages: phải là danh sách")
            passage_list = []
        for idx, p in enumerate(passage_list):
            pctx = f"{fname}.passages[{idx}]"
            if not isinstance(p, dict):
                errors.append(f"{pctx}: phải là object")
                continue
            _check_allowed_keys(p, PASSAGE_KEYS, pctx, errors)
            paid = p.get("id")
            if not _is_non_blank(paid):
                errors.append(f"{pctx}: thiếu id")
            elif paid in passages_by_id:
                errors.append(f"{pctx}: phát hiện trùng passage.id '{paid}'")
            else:
                passages_by_id[paid] = p
                passage_pack_map[paid] = fname
            if p.get("phase", "VACT") not in EXAM_PHASES:
                errors.append(f"{pctx} ({paid}): phase không hợp lệ")
            for req in ("title", "cefrLevel"):
                if not _is_non_blank(p.get(req)):
                    errors.append(f"{pctx} ({paid}): thiếu {req}")
            if "textType" in p and not _is_non_blank(p["textType"]):
                errors.append(f"{pctx} ({paid}): textType trống")
            _check_str_list(p.get("paragraphs"), f"{pctx}.paragraphs", errors, allow_empty=False)
            if "sentences" in p:
                _check_str_list(p["sentences"], f"{pctx}.sentences", errors, allow_empty=True)
            if "wordCount" in p and (not _is_int(p["wordCount"]) or p["wordCount"] < 0):
                errors.append(f"{pctx}.wordCount: phải là số nguyên >= 0")

        # Questions
        q_list = pdata.get("questions", [])
        if not isinstance(q_list, list):
            errors.append(f"{fname}.questions: phải là danh sách")
            q_list = []
        for idx, q in enumerate(q_list):
            qctx = f"{fname}.questions[{idx}]"
            if not isinstance(q, dict):
                errors.append(f"{qctx}: phải là object")
                continue
            _check_allowed_keys(q, QUESTION_KEYS, qctx, errors)
            qid = q.get("id")
            if not _is_non_blank(qid):
                errors.append(f"{qctx}: thiếu id")
            elif qid in questions_by_id:
                errors.append(f"{qctx}: phát hiện trùng question.id '{qid}'")
            else:
                questions_by_id[qid] = q
                question_pack_map[qid] = fname
            qtype = q.get("type")
            if qtype not in QUESTION_TYPES:
                errors.append(f"{qctx} ({qid}): type không hợp lệ ({qtype})")
            if q.get("phase", "VACT") not in EXAM_PHASES:
                errors.append(f"{qctx} ({qid}): phase không hợp lệ ({q.get('phase')})")
            for req in ("prompt", "trapTag"):
                if not _is_non_blank(q.get(req)):
                    errors.append(f"{qctx} ({qid}): thiếu {req}")
            if "difficulty" in q and not _is_non_blank(q["difficulty"]):
                errors.append(f"{qctx} ({qid}): difficulty trống")
            if "sourceLabel" in q and not isinstance(q["sourceLabel"], str):
                errors.append(f"{qctx} ({qid}): sourceLabel phải là chuỗi")
            opts = _check_str_list(q.get("options"), f"{qctx}.options", errors, allow_empty=False)
            if isinstance(opts, list) and len(opts) != 4:
                errors.append(f"{qctx} ({qid}): phải có đúng 4 phương án (hiện có {len(opts)})")
            cidx = q.get("correctIndex")
            if not _is_int(cidx) or not (0 <= cidx <= 3):
                errors.append(f"{qctx} ({qid}): correctIndex ({cidx}) nằm ngoài phạm vi 0..3")
            exps = _check_str_list(q.get("optionExplanations"), f"{qctx}.optionExplanations", errors, allow_empty=False)
            if isinstance(exps, list) and len(exps) != 4:
                errors.append(f"{qctx} ({qid}): phải có đúng 4 giải thích phương án (hiện có {len(exps)})")
            segs = q.get("segments", [])
            if not isinstance(segs, list):
                errors.append(f"{qctx}.segments: phải là danh sách")
                segs = []
            else:
                for sidx, seg in enumerate(segs):
                    if not _is_non_blank(seg):
                        errors.append(f"{qctx}.segments[{sidx}]: chuỗi trống")
            if qtype == "THPT_ORDERING" and len(segs) < 3:
                errors.append(f"{qctx} ({qid}): dạng THPT_ORDERING phải có ít nhất 3 đoạn segments")
            if qtype == "VACT_ERROR_ID" and segs and len(segs) != 4:
                errors.append(f"{qctx} ({qid}): dạng VACT_ERROR_ID nếu khai báo segments phải có đúng 4 cụm")

        # Mock exams
        m_list = pdata.get("mockExams", [])
        if not isinstance(m_list, list):
            errors.append(f"{fname}.mockExams: phải là danh sách")
            m_list = []
        for idx, mock in enumerate(m_list):
            mkctx = f"{fname}.mockExams[{idx}]"
            if not isinstance(mock, dict):
                errors.append(f"{mkctx}: phải là object")
                continue
            _check_allowed_keys(mock, MOCK_EXAM_KEYS, mkctx, errors)
            mkid = mock.get("id")
            if not _is_non_blank(mkid):
                errors.append(f"{mkctx}: thiếu id")
            elif mkid in mock_ids:
                errors.append(f"{mkctx}: phát hiện trùng mockExam.id '{mkid}'")
            else:
                mock_ids.add(mkid)
            if not _is_non_blank(mock.get("title")):
                errors.append(f"{mkctx} ({mkid}): thiếu title")
            if mock.get("phase") not in EXAM_PHASES:
                errors.append(f"{mkctx} ({mkid}): phase không hợp lệ")
            if not _is_int(mock.get("durationMinutes")) or mock["durationMinutes"] <= 0:
                errors.append(f"{mkctx} ({mkid}): durationMinutes phải > 0")
            if "description" in mock and not isinstance(mock["description"], str):
                errors.append(f"{mkctx} ({mkid}): description phải là chuỗi")
            q_ids = _check_str_list(mock.get("questionIds"), f"{mkctx}.questionIds", errors, allow_empty=False)
            seen_in_mock: set[str] = set()
            for qid in q_ids:
                if qid in seen_in_mock:
                    errors.append(f"{mkctx} ({mkid}): trùng questionId '{qid}'")
                seen_in_mock.add(qid)
            mocks_list.append((fname, mock))

    # Cross-pack referential checks
    mock_question_ids: set[str] = set()
    for fname, mock in mocks_list:
        q_ids = mock.get("questionIds")
        if isinstance(q_ids, list):
            for qid in q_ids:
                if isinstance(qid, str):
                    mock_question_ids.add(qid)
                    if qid not in questions_by_id:
                        errors.append(f"{fname}: đề '{mock.get('id')}' tham chiếu questionId '{qid}' không tồn tại")
        validate_mock_blueprint(mock, questions_by_id, fname, errors)

    passage_questions: dict[str, list[dict[str, Any]]] = {paid: [] for paid in passages_by_id}
    for qid, q in questions_by_id.items():
        fname = question_pack_map[qid]
        mod_id = q.get("moduleId")
        if mod_id is not None:
            if not _is_non_blank(mod_id):
                errors.append(f"{fname}: câu hỏi '{qid}' có moduleId trống")
            elif grammar_module_ids and mod_id not in grammar_module_ids:
                errors.append(f"{fname}: câu hỏi '{qid}' tham chiếu moduleId '{mod_id}' không tồn tại")

        qtype = q.get("type")
        paid = q.get("passageId")
        ev_idx = q.get("evidenceSentenceIdx")
        if qtype in {"VACT_READING", "THPT_READING"} and not _is_non_blank(paid):
            errors.append(f"{fname}: câu hỏi '{qid}' dạng {qtype} bắt buộc phải có passageId hợp lệ")
        if paid is not None:
            if not _is_non_blank(paid):
                errors.append(f"{fname}: câu hỏi '{qid}' có passageId trống")
            elif paid not in passages_by_id:
                errors.append(f"{fname}: câu hỏi '{qid}' tham chiếu passageId '{paid}' không tồn tại")
            else:
                passage_questions[paid].append(q)
                if ev_idx is not None:
                    scount = len(resolve_sentences(passages_by_id[paid]))
                    if scount == 0:
                        errors.append(
                            f"{fname}: câu hỏi '{qid}' có evidenceSentenceIdx={ev_idx} "
                            f"nhưng bài '{paid}' không có câu hợp lệ nào"
                        )
                    elif not _is_int(ev_idx) or not (0 <= ev_idx < scount):
                        errors.append(
                            f"{fname}: câu hỏi '{qid}' có evidenceSentenceIdx={ev_idx} "
                            f"nằm ngoài phạm vi 0..{scount - 1} của bài '{paid}'"
                        )
        elif ev_idx is not None:
            errors.append(f"{fname}: câu hỏi '{qid}' có evidenceSentenceIdx={ev_idx} nhưng thiếu passageId")

    stats["vocab"] = len(vocab_ids)
    stats["grammar_modules"] = len(grammar_module_ids)
    stats["questions"] = len(questions_by_id)
    stats["passages"] = len(passages_by_id)
    stats["grammar_drills"] = sum(
        1
        for qid, q in questions_by_id.items()
        if _is_non_blank(q.get("moduleId"))
        and qid not in mock_question_ids
        and str(q.get("difficulty", "")).upper() != "DIAGNOSTIC"
    )
    stats["standalone_vact_passages"] = sum(
        1
        for paid, p in passages_by_id.items()
        if p.get("phase", "VACT") == "VACT"
        and p.get("textType", "ARTICLE") not in {"AD", "LEAFLET", "CLOZE"}
        and not any(q.get("id") in mock_question_ids for q in passage_questions[paid])
        and not (
            passage_questions[paid]
            and all(str(q.get("difficulty", "")).upper() == "DIAGNOSTIC" for q in passage_questions[paid])
        )
    )
    stats["standalone_thpt_passages"] = sum(
        1
        for paid, p in passages_by_id.items()
        if p.get("phase") == "THPTQG"
        and p.get("textType", "ARTICLE") not in {"AD", "LEAFLET", "CLOZE"}
        and not any(q.get("id") in mock_question_ids for q in passage_questions[paid])
        and not (
            passage_questions[paid]
            and all(str(q.get("difficulty", "")).upper() == "DIAGNOSTIC" for q in passage_questions[paid])
        )
    )
    stats["vact_mocks"] = sum(1 for _, m in mocks_list if m.get("phase") == "VACT")
    stats["thpt_mocks"] = sum(1 for _, m in mocks_list if m.get("phase") == "THPTQG")

    # Threshold assertions
    if expect_glossary_min is not None and stats["glossary_entries"] < expect_glossary_min:
        errors.append(
            f"Ngưỡng glossary không đạt: có {stats['glossary_entries']} mục từ < yêu cầu {expect_glossary_min}"
        )
    if expect_grammar_modules is not None and stats["grammar_modules"] != expect_grammar_modules:
        errors.append(
            f"Số chuyên đề ngữ pháp không khớp: có {stats['grammar_modules']} != yêu cầu {expect_grammar_modules}"
        )
    if expect_grammar_questions_min is not None and stats["grammar_drills"] < expect_grammar_questions_min:
        errors.append(
            f"Ngưỡng câu luyện ngữ pháp không đạt: có {stats['grammar_drills']} < yêu cầu {expect_grammar_questions_min}"
        )
    if expect_vocab_min is not None and stats["vocab"] < expect_vocab_min:
        errors.append(f"Ngưỡng từ vựng không đạt: có {stats['vocab']} < yêu cầu {expect_vocab_min}")
    if expect_vact_passages_min is not None and stats["standalone_vact_passages"] < expect_vact_passages_min:
        errors.append(
            f"Ngưỡng bài đọc V-ACT không đạt: có {stats['standalone_vact_passages']} < yêu cầu {expect_vact_passages_min}"
        )
    if expect_thpt_passages_min is not None and stats["standalone_thpt_passages"] < expect_thpt_passages_min:
        errors.append(
            f"Ngưỡng bài đọc THPTQG không đạt: có {stats['standalone_thpt_passages']} < yêu cầu {expect_thpt_passages_min}"
        )
    if expect_vact_mocks is not None and stats["vact_mocks"] < expect_vact_mocks:
        errors.append(
            f"Số đề thi thử V-ACT không đạt: có {stats['vact_mocks']} < yêu cầu {expect_vact_mocks}"
        )
    if expect_vact_mocks is not None and stats["vact_mocks"] > expect_vact_mocks:
        errors.append(
            f"Số đề thi thử V-ACT vượt yêu cầu: có {stats['vact_mocks']} != yêu cầu {expect_vact_mocks}"
        )
    if expect_thpt_mocks is not None and stats["thpt_mocks"] != expect_thpt_mocks:
        errors.append(
            f"Số đề thi thử THPTQG không khớp: có {stats['thpt_mocks']} != yêu cầu {expect_thpt_mocks}"
        )

    return errors, stats


def _make_sample_question(
    qid: str,
    qtype: str,
    phase: str,
    *,
    module_id: str | None = None,
    passage_id: str | None = None,
    evidence_idx: int | None = None,
    difficulty: str = "MOCK",
    segments: list[str] | None = None,
) -> dict[str, Any]:
    q: dict[str, Any] = {
        "id": qid,
        "type": qtype,
        "phase": phase,
        "difficulty": difficulty,
        "prompt": f"Sample prompt for {qid}?",
        "options": ["Option A", "Option B", "Option C", "Option D"],
        "correctIndex": 1,
        "optionExplanations": ["Sai A", "Đúng B", "Sai C", "Sai D"],
        "trapTag": "SAMPLE_TRAP",
    }
    if module_id is not None:
        q["moduleId"] = module_id
    if passage_id is not None:
        q["passageId"] = passage_id
    if evidence_idx is not None:
        q["evidenceSentenceIdx"] = evidence_idx
    if segments is not None:
        q["segments"] = segments
    elif qtype == "THPT_ORDERING":
        q["segments"] = ["a. Hello.", "b. Hi there.", "c. How are you?"]
    elif qtype == "VACT_ERROR_ID":
        q["segments"] = ["seg A", "seg B", "seg C", "seg D"]
    return q


def _build_valid_fixture(root: Path) -> None:
    glossary = {
        "schemaVersion": 1,
        "license": "CC-BY-SA-4.0",
        "attribution": "Wiktionary contributors via Kaikki.org",
        "entries": [
            {"lemma": "mitigate", "pos": "v", "ipa": "/ˈmɪt.ɪ.ɡeɪt/", "meaningVi": "giảm nhẹ", "cefrLevel": "B2"},
            {"lemma": "measure", "pos": "n", "ipa": "/ˈmeʒ.ə/", "meaningVi": "biện pháp", "cefrLevel": "B2"},
        ],
    }
    (root / "offline_glossary_v1.json").write_text(json.dumps(glossary, ensure_ascii=False), encoding="utf-8")

    grammar_pack = {
        "schemaVersion": 1,
        "packId": "grammar_test",
        "title": "Grammar Test",
        "phase": "VACT",
        "vocab": [
            {
                "id": "v_1",
                "word": "measures",
                "pos": "n",
                "ipa": "/ˈmeʒ.əz/",
                "meaningVi": "biện pháp",
                "theme": "Environment",
                "cefrLevel": "B2",
                "clozeSentence": "Take urgent ____ now.",
                "clozeAnswer": "measures",
            }
        ],
        "grammarModules": [
            {
                "id": "g_1",
                "orderIndex": 1,
                "title": "SVA",
                "coreIdeaVi": "Động từ chia theo chủ ngữ chính.",
                "formulaAndSignals": ["The number of + N(pl) + V(sg)"],
                "trapMatrix": [
                    {
                        "signal": "The number of",
                        "commonMistake": "Dùng V số nhiều",
                        "reason": "Nhầm N sau of",
                        "rule": "Dùng V số ít",
                        "contrastExample": "The number is / A number are",
                        "selfCheck": "The number ____ rising.",
                    }
                ],
                "phase": "VACT",
            }
        ],
        "passages": [
            {
                "id": "p_standalone",
                "title": "Standalone VACT",
                "phase": "VACT",
                "cefrLevel": "B2",
                "paragraphs": ["First sentence. Second sentence."],
                "wordCount": 4,
            }
        ],
        "questions": [
            _make_sample_question("qd_1", "VACT_WORD_CHOICE", "VACT", module_id="g_1", difficulty="STARTER"),
            _make_sample_question(
                "qr_1", "VACT_READING", "VACT", passage_id="p_standalone", evidence_idx=1, difficulty="STARTER"
            ),
        ],
    }
    (root / "grammar_test.json").write_text(json.dumps(grammar_pack, ensure_ascii=False), encoding="utf-8")

    # V-ACT mock: exact 5 + 5 + 5 + 7 + 8 = 30
    vact_qs: list[dict[str, Any]] = []
    for i in range(5):
        vact_qs.append(_make_sample_question(f"vm_wc_{i}", "VACT_WORD_CHOICE", "VACT"))
        vact_qs.append(_make_sample_question(f"vm_er_{i}", "VACT_ERROR_ID", "VACT"))
        vact_qs.append(_make_sample_question(f"vm_cm_{i}", "VACT_CLOSEST_MEANING", "VACT"))
    for i in range(7):
        vact_qs.append(_make_sample_question(f"vm_r1_{i}", "VACT_READING", "VACT", passage_id="p_vm1", evidence_idx=0))
    for i in range(8):
        vact_qs.append(_make_sample_question(f"vm_r2_{i}", "VACT_READING", "VACT", passage_id="p_vm2", evidence_idx=1))
    vact_mock_pack = {
        "schemaVersion": 1,
        "packId": "mock_vact_test",
        "title": "VACT Mock Test",
        "phase": "VACT",
        "passages": [
            {"id": "p_vm1", "title": "P1", "phase": "VACT", "cefrLevel": "B2", "paragraphs": ["One. Two."]},
            {"id": "p_vm2", "title": "P2", "phase": "VACT", "cefrLevel": "B2", "paragraphs": ["One. Two."]},
        ],
        "questions": vact_qs,
        "mockExams": [
            {
                "id": "m_vact_1",
                "title": "V-ACT Mock #1",
                "phase": "VACT",
                "durationMinutes": 40,
                "questionIds": [q["id"] for q in vact_qs],
            }
        ],
    }
    (root / "mock_vact_test.json").write_text(json.dumps(vact_mock_pack, ensure_ascii=False), encoding="utf-8")

    # THPTQG mock: exact 6 + 6 + 5 + 5 + 8 + 10 = 40
    thpt_qs: list[dict[str, Any]] = []
    for i in range(6):
        thpt_qs.append(_make_sample_question(f"tm_ad_{i}", "THPT_AD_CLOZE", "THPTQG"))
        thpt_qs.append(_make_sample_question(f"tm_lf_{i}", "THPT_LEAFLET_CLOZE", "THPTQG"))
    for i in range(5):
        thpt_qs.append(_make_sample_question(f"tm_or_{i}", "THPT_ORDERING", "THPTQG"))
        thpt_qs.append(_make_sample_question(f"tm_cl_{i}", "THPT_CLAUSE_INSERT", "THPTQG"))
    for i in range(8):
        thpt_qs.append(_make_sample_question(f"tm_r1_{i}", "THPT_READING", "THPTQG", passage_id="p_tm1", evidence_idx=0))
    for i in range(10):
        thpt_qs.append(_make_sample_question(f"tm_r2_{i}", "THPT_READING", "THPTQG", passage_id="p_tm2", evidence_idx=1))
    thpt_mock_pack = {
        "schemaVersion": 1,
        "packId": "mock_thpt_test",
        "title": "THPTQG Mock Test",
        "phase": "THPTQG",
        "passages": [
            {"id": "p_tm1", "title": "T1", "phase": "THPTQG", "cefrLevel": "B2", "paragraphs": ["One. Two."]},
            {"id": "p_tm2", "title": "T2", "phase": "THPTQG", "cefrLevel": "B2", "paragraphs": ["One. Two."]},
        ],
        "questions": thpt_qs,
        "mockExams": [
            {
                "id": "m_thpt_1",
                "title": "THPTQG Mock #1",
                "phase": "THPTQG",
                "durationMinutes": 50,
                "questionIds": [q["id"] for q in thpt_qs],
            }
        ],
    }
    (root / "mock_thpt_test.json").write_text(json.dumps(thpt_mock_pack, ensure_ascii=False), encoding="utf-8")

    manifest = {
        "schemaVersion": 1,
        "seedVersion": 1,
        "glossaryFile": "offline_glossary_v1.json",
        "packs": [
            {"packId": "grammar_test", "fileName": "grammar_test.json", "phase": "VACT"},
            {"packId": "mock_vact_test", "fileName": "mock_vact_test.json", "phase": "VACT"},
            {"packId": "mock_thpt_test", "fileName": "mock_thpt_test.json", "phase": "THPTQG"},
        ],
    }
    (root / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False), encoding="utf-8")


def run_self_test() -> int:
    failures: list[str] = []

    def expect_fail(name: str, mutator, expected_substr: str) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _build_valid_fixture(root)
            mutator(root)
            errs, _ = validate_seed_dir(root)
            if not errs:
                failures.append(f"[FAIL] {name}: expected error containing '{expected_substr}', got 0 errors")
            elif not any(expected_substr in e for e in errs):
                failures.append(f"[FAIL] {name}: expected '{expected_substr}', got {errs}")

    # 1. Happy path with all threshold flags
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        _build_valid_fixture(root)
        errs, stats = validate_seed_dir(
            root,
            expect_glossary_min=2,
            expect_grammar_modules=1,
            expect_grammar_questions_min=1,
            expect_vocab_min=1,
            expect_vact_passages_min=1,
            expect_vact_mocks=1,
            expect_thpt_mocks=1,
        )
        if errs:
            failures.append(f"[FAIL] valid_fixture: unexpected errors {errs}")
        if stats["vact_mocks"] != 1 or stats["thpt_mocks"] != 1:
            failures.append(f"[FAIL] valid_fixture: unexpected stats {stats}")

    def mutate_json(root: Path, filename: str, fn) -> None:
        p = root / filename
        data = json.loads(p.read_text(encoding="utf-8"))
        fn(data)
        p.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")

    expect_fail("bad_schema_version", lambda r: mutate_json(r, "grammar_test.json", lambda d: d.__setitem__("schemaVersion", 2)), "schemaVersion")
    expect_fail("bad_correct_index", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["questions"][0].__setitem__("correctIndex", 4)), "correctIndex")
    expect_fail("bad_options_len", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["questions"][0].__setitem__("options", ["A", "B"])), "4 phương án")
    expect_fail("bad_explanations_len", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["questions"][0].__setitem__("optionExplanations", ["A"])), "4 giải thích")
    expect_fail("cross_pack_dup_question_id", lambda r: mutate_json(r, "mock_vact_test.json", lambda d: d["questions"].append(_make_sample_question("qd_1", "VACT_WORD_CHOICE", "VACT"))), "trùng question.id")
    expect_fail("cross_pack_dup_vocab_word", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["vocab"].append({**d["vocab"][0], "id": "v_2", "word": "MEASURES", "pos": "N"})), "trùng từ vựng")
    expect_fail("missing_cloze_blank", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["vocab"][0].__setitem__("clozeSentence", "No blank here.")), "____")
    expect_fail("evidence_oob", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["questions"][1].__setitem__("evidenceSentenceIdx", 5)), "evidenceSentenceIdx")
    expect_fail("ordering_too_few_segments", lambda r: mutate_json(r, "mock_thpt_test.json", lambda d: d["questions"][12].__setitem__("segments", ["a.", "b."])), "THPT_ORDERING")
    expect_fail("vact_mock_wrong_split", lambda r: mutate_json(r, "mock_vact_test.json", lambda d: d["questions"][15].__setitem__("passageId", "p_vm2")), "7+8")
    expect_fail("thpt_mock_wrong_count", lambda r: mutate_json(r, "mock_thpt_test.json", lambda d: d["mockExams"][0]["questionIds"].pop()), "40 câu")
    expect_fail("glossary_dup_entry", lambda r: mutate_json(r, "offline_glossary_v1.json", lambda d: d["entries"].append({**d["entries"][0], "lemma": "MITIGATE"})), "trùng mục từ")
    expect_fail("unknown_json_key", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["vocab"][0].__setitem__("bogusKey", 123)), "unknown keys")
    expect_fail("fenced_seed_file", lambda r: (r / "grammar_test.json").write_text("```json\n{}\n```", encoding="utf-8"), "markdown fence")
    expect_fail("non_list_question_ids_no_crash", lambda r: mutate_json(r, "mock_vact_test.json", lambda d: d["mockExams"][0].__setitem__("questionIds", 123)), "questionIds: phải là danh sách")
    expect_fail("non_list_paragraphs_no_crash", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["passages"][0].__setitem__("paragraphs", None)), "paragraphs: phải là danh sách")
    expect_fail("vact_reading_missing_passage", lambda r: mutate_json(r, "grammar_test.json", lambda d: d["questions"].append(_make_sample_question("qr_nopass", "VACT_READING", "VACT"))), "VACT_READING")
    expect_fail("thpt_reading_missing_passage", lambda r: mutate_json(r, "mock_thpt_test.json", lambda d: d["questions"].append(_make_sample_question("tr_nopass", "THPT_READING", "THPTQG"))), "THPT_READING")

    # Homograph (same word, different POS) must pass
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        _build_valid_fixture(root)
        mutate_json(root, "grammar_test.json", lambda d: d["vocab"].append({**d["vocab"][0], "id": "v_homograph", "word": "MEASURES", "pos": "v"}))
        errs, _ = validate_seed_dir(root)
        if errs:
            failures.append(f"[FAIL] vocab_homograph_allowed: unexpected errors {errs}")

    # Threshold failure check
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        _build_valid_fixture(root)
        errs, _ = validate_seed_dir(root, expect_vocab_min=10)
        if not any("Ngưỡng từ vựng" in e for e in errs):
            failures.append(f"[FAIL] threshold_vocab_min: expected vocab threshold error, got {errs}")

    if failures:
        for line in failures:
            print(line, file=sys.stderr)
        return 1

    print("SELF-TEST OK: 21/21 checks passed")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Validate LexiVACT seed asset directory against LexiVactPackV1.")
    parser.add_argument("--seed-dir", type=Path, help="Path to seed directory containing manifest.json")
    parser.add_argument("--self-test", action="store_true", help="Run built-in validator self-tests")
    parser.add_argument("--expect-glossary-min", type=int, default=None)
    parser.add_argument("--expect-grammar-modules", type=int, default=None)
    parser.add_argument("--expect-grammar-questions-min", type=int, default=None)
    parser.add_argument("--expect-vocab-min", type=int, default=None)
    parser.add_argument("--expect-vact-passages-min", type=int, default=None)
    parser.add_argument("--expect-thpt-passages-min", type=int, default=None)
    parser.add_argument("--expect-vact-mocks", type=int, default=None)
    parser.add_argument("--expect-thpt-mocks", type=int, default=None)
    args = parser.parse_args(argv)

    if args.self_test:
        return run_self_test()

    if args.seed_dir is None:
        parser.error("Cần truyền --seed-dir <dir> hoặc --self-test")

    errors, stats = validate_seed_dir(
        args.seed_dir,
        expect_glossary_min=args.expect_glossary_min,
        expect_grammar_modules=args.expect_grammar_modules,
        expect_grammar_questions_min=args.expect_grammar_questions_min,
        expect_vocab_min=args.expect_vocab_min,
        expect_vact_passages_min=args.expect_vact_passages_min,
        expect_thpt_passages_min=args.expect_thpt_passages_min,
        expect_vact_mocks=args.expect_vact_mocks,
        expect_thpt_mocks=args.expect_thpt_mocks,
    )
    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        print(f"FAILED: {len(errors)} error(s) | stats={stats}", file=sys.stderr)
        return 1

    print(f"OK: 0 errors | stats={stats}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
