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
from collections import Counter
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

# Essential function words guaranteed inclusion regardless of CEFR/frequency cap.
CORE_FUNCTION_SPECS: list[tuple[str, str, str, str]] = [
    ("a", "det", "/ə/", "A1"),
    ("an", "det", "/æn/", "A1"),
    ("the", "det", "/ðə/", "A1"),
    ("at", "prep", "/æt/", "A1"),
    ("who", "pron", "/hu/", "A1"),
    ("are", "v", "/ɑr/", "A1"),
    ("can", "v", "/kæn/", "A1"),
    ("will", "v", "/wɪl/", "A1"),
    ("may", "v", "/meɪ/", "A1"),
    ("it", "pron", "/ɪt/", "A1"),
    ("in", "prep", "/ɪn/", "A1"),
    ("on", "prep", "/ɑn/", "A1"),
    ("of", "prep", "/ʌv/", "A1"),
    ("to", "prep", "/tu/", "A1"),
    ("for", "prep", "/fɔr/", "A1"),
    ("with", "prep", "/wɪð/", "A1"),
    ("from", "prep", "/frəm/", "A1"),
    ("by", "prep", "/baɪ/", "A1"),
]

# Skip archaic/confusing secondary POS entries on ultra-common words.
SKIP_LEMMA_POS = {
    ("may", "n"),      # archaic "cô gái, trinh nữ"
    ("are", "n"),      # metric unit "a"
    ("an", "n"),
    ("it", "n"),       # niche noun entry; keep pronoun "it"
    ("fine", "n"),     # keep common adj/v overrides
}

# Curated Vietnamese learner-friendly meanings for the most polysemous A1-B2
# function words, modals, and everyday verbs/nouns where open-dict ordering
# frequently promotes archaic or technical jargon senses.
CORE_LEARNER_OVERRIDES: dict[tuple[str, str], str] = {
    ("a", "det"): "một (mạo từ không xác định trước âm phụ âm)",
    ("an", "det"): "một (mạo từ không xác định trước âm nguyên âm)",
    ("the", "det"): "mạo từ xác định (chỉ đối tượng đã biết/duy nhất)",
    ("at", "prep"): "ở, tại (địa điểm, thời điểm cụ thể)",
    ("who", "pron"): "ai; người mà (đại từ quan hệ chỉ người)",
    ("are", "v"): "thì, là, ở (dạng số nhiều/ngôi 'you' của 'be')",
    ("can", "v"): "có thể (chỉ khả năng hoặc sự cho phép)",
    ("can", "n"): "lon, hộp thiếc",
    ("will", "v"): "sẽ (chỉ tương lai hoặc ý chí)",
    ("will", "n"): "ý chí, sự quyết tâm; di chúc",
    ("may", "v"): "có thể, có lẽ (chỉ khả năng/xin phép)",
    ("it", "pron"): "nó (đại từ chỉ vật, sự việc)",
    ("in", "prep"): "trong, ở trong; vào (tháng, năm, buổi)",
    ("on", "prep"): "trên, ở trên; vào (ngày, thứ)",
    ("of", "prep"): "của, thuộc về",
    ("to", "prep"): "đến, tới; cho",
    ("for", "prep"): "cho, vì; trong khoảng (thời gian)",
    ("with", "prep"): "với, cùng với; bằng",
    ("from", "prep"): "từ, xuất phát từ",
    ("by", "prep"): "bởi, bằng; trước (mốc thời gian)",
    ("join", "v"): "tham gia, gia nhập; nối lại",
    ("set", "v"): "đặt, để; thiết lập; (mặt trời) lặn",
    ("set", "n"): "bộ, tập hợp; hiệp (thể thao)",
    ("lead", "v"): "dẫn dắt, lãnh đạo; dẫn đến",
    ("lead", "n"): "sự dẫn đầu; vai chính; chì (kim loại)",
    ("watch", "v"): "xem, theo dõi, quan sát",
    ("watch", "n"): "đồng hồ đeo tay; ca trực, sự theo dõi",
    ("stand", "v"): "đứng; chịu đựng",
    ("stand", "n"): "quầy hàng; khán đài; lập trường",
    ("right", "adj"): "đúng, chính xác; bên phải",
    ("right", "adv"): "ngay; về bên phải; đúng cách",
    ("right", "n"): "quyền, quyền lợi; bên phải; điều phải",
    ("close", "v"): "đóng, khép lại; kết thúc",
    ("close", "adj"): "gần; thân thiết; sát sao",
    ("bank", "n"): "ngân hàng; bờ (sông, hồ)",
    ("bank", "v"): "gửi tiền ngân hàng; dựa vào",
    ("book", "n"): "sách, quyển sách",
    ("book", "v"): "đặt trước (vé, phòng)",
    ("fine", "adj"): "ổn, khỏe, tốt đẹp; mịn, tinh tế",
    ("fine", "v"): "phạt tiền",
    ("fine", "adv"): "tốt, ổn",
    ("park", "n"): "công viên; khu vực đỗ xe",
    ("park", "v"): "đỗ xe, đậu xe",
    ("point", "n"): "điểm; ý chính; mũi nhọn",
    ("point", "v"): "chỉ, trỏ; hướng về",
    ("order", "n"): "trật tự; mệnh lệnh; đơn đặt hàng",
    ("order", "v"): "ra lệnh; đặt hàng, gọi món",
    ("matter", "n"): "vấn đề, chuyện; vật chất",
    ("matter", "v"): "quan trọng, có ý nghĩa",
    ("state", "n"): "tình trạng, trạng thái; bang; nhà nước",
    ("state", "v"): "nêu rõ, tuyên bố, phát biểu",
    ("make", "v"): "làm, tạo ra; khiến cho",
    ("take", "v"): "lấy, cầm; đưa đi; tốn (thời gian)",
    ("get", "v"): "nhận được, có được; trở nên; đến",
    ("run", "v"): "chạy; vận hành, điều hành",
    ("run", "n"): "lượt chạy; quãng thời gian liên tiếp",
    ("play", "v"): "chơi; đóng vai; phát (nhạc/video)",
    ("play", "n"): "vở kịch; trò chơi, cách chơi",
    ("work", "v"): "làm việc; hoạt động, có hiệu quả",
    ("work", "n"): "công việc; tác phẩm",
    ("turn", "v"): "quay, rẽ; trở nên; đến lượt",
    ("turn", "n"): "lượt; khúc rẽ; sự chuyển hướng",
    ("hold", "v"): "giữ, cầm; tổ chức; chứa được",
    ("hold", "n"): "sự nắm giữ; tầm ảnh hưởng",
    ("keep", "v"): "giữ; tiếp tục; duy trì",
    ("leave", "v"): "rời đi; để lại; bỏ lại",
    ("leave", "n"): "kỳ nghỉ phép, sự cho phép",
    ("mean", "v"): "có nghĩa là; có ý định",
    ("mean", "adj"): "keo kiệt; xấu tính; trung bình",
    ("match", "n"): "trận đấu; que diêm; cặp phù hợp",
    ("match", "v"): "khớp, phù hợp; sánh ngang",
    ("bear", "v"): "chịu đựng; mang; sinh ra",
    ("bear", "n"): "con gấu",
    ("fair", "adj"): "công bằng; khá tốt; sáng (da/tóc)",
    ("fair", "n"): "hội chợ, triển lãm",
    ("kind", "n"): "loại, kiểu, hạng",
    ("kind", "adj"): "tử tế, tốt bụng",
    ("light", "n"): "ánh sáng; đèn",
    ("light", "adj"): "nhẹ; sáng (màu)",
    ("light", "v"): "thắp sáng, châm lửa",
    ("date", "n"): "ngày tháng; buổi hẹn; quả chà là",
    ("date", "v"): "hẹn hò; có niên đại từ",
    ("spring", "n"): "mùa xuân; con suối; lò xo",
    ("spring", "v"): "nhảy bật lên; bắt nguồn từ",
    ("train", "n"): "tàu hỏa, xe lửa",
    ("train", "v"): "đào tạo, huấn luyện, rèn luyện",
    ("address", "n"): "địa chỉ; bài diễn văn",
    ("address", "v"): "giải quyết (vấn đề); phát biểu trước",
    ("change", "v"): "thay đổi, đổi mới; đổi (tiền)",
    ("change", "n"): "sự thay đổi; tiền thừa",
    ("charge", "v"): "tính phí; sạc (pin); buộc tội",
    ("charge", "n"): "chi phí; sự phụ trách; cáo buộc",
    ("check", "v"): "kiểm tra, rà soát; xác minh",
    ("check", "n"): "sự kiểm tra; hóa đơn; séc",
    ("clear", "adj"): "rõ ràng, trong trẻo; minh bạch",
    ("clear", "v"): "dọn sạch; làm rõ; vượt qua",
    ("cover", "v"): "che phủ; bao gồm; chi trả; đưa tin",
    ("cover", "n"): "vỏ bọc, bìa sách; nơi trú ẩn",
    ("current", "adj"): "hiện tại, hiện hành",
    ("current", "n"): "dòng chảy, dòng điện; xu hướng",
    ("degree", "n"): "độ; mức độ; bằng cấp đại học",
    ("draw", "v"): "vẽ; rút ra; thu hút; hòa",
    ("draw", "n"): "trận hòa; sự rút thăm",
    ("drive", "v"): "lái xe; thúc đẩy, tạo động lực",
    ("drive", "n"): "chuyến đi xe; động lực; ổ đĩa",
    ("drop", "v"): "rơi, đánh rơi; giảm xuống; bỏ học",
    ("drop", "n"): "giọt; sự sụt giảm",
    ("express", "v"): "bày tỏ, diễn đạt",
    ("express", "adj"): "tốc hành, nhanh; rõ ràng",
    ("face", "n"): "khuôn mặt; bề mặt",
    ("face", "v"): "đối mặt với; hướng về",
    ("fall", "v"): "rơi, ngã; giảm xuống",
    ("fall", "n"): "sự sụt giảm; mùa thu (Anh–Mỹ)",
    ("fast", "adj"): "nhanh; chặt (màu/khóa)",
    ("fast", "adv"): "nhanh chóng",
    ("field", "n"): "cánh đồng; lĩnh vực; sân thi đấu",
    ("figure", "n"): "con số, số liệu; hình dáng; nhân vật",
    ("figure", "v"): "nghĩ rằng; tính toán; nhận ra",
    ("file", "n"): "tệp tin, hồ sơ, tài liệu",
    ("file", "v"): "nộp, lưu trữ (hồ sơ)",
    ("fit", "v"): "vừa vặn; phù hợp; lắp đặt",
    ("fit", "adj"): "khỏe mạnh, cân đối; phù hợp",
    ("fit", "n"): "cơn (ho/giận); độ vừa vặn",
    ("fix", "v"): "sửa chữa; cố định; ấn định",
    ("flat", "adj"): "bằng phẳng; xẹp (lốp); nhạt",
    ("flat", "n"): "căn hộ",
    ("form", "n"): "hình thức; biểu mẫu, đơn; dạng",
    ("form", "v"): "hình thành, thành lập; tạo thành",
    ("free", "adj"): "miễn phí; tự do; rảnh rỗi",
    ("free", "v"): "giải phóng, trả tự do",
    ("general", "adj"): "chung, phổ quát, tổng quát",
    ("general", "n"): "vị tướng",
    ("ground", "n"): "mặt đất; nền tảng; cơ sở, lý do",
    ("ground", "v"): "đặt nền tảng; cấm bay",
    ("hand", "n"): "bàn tay; kim (đồng hồ); sự giúp đỡ",
    ("hand", "v"): "đưa, trao tay",
    ("head", "n"): "đầu; người đứng đầu, trưởng bộ phận",
    ("head", "v"): "dẫn đầu; tiến về phía",
    ("interest", "n"): "sự quan tâm, sở thích; lãi suất; lợi ích",
    ("interest", "v"): "gây hứng thú, làm quan tâm",
    ("issue", "n"): "vấn đề; số báo/tạp chí; đợt phát hành",
    ("issue", "v"): "ban hành, phát hành, cấp phát",
    ("key", "n"): "chìa khóa; phím; đáp án; yếu tố then chốt",
    ("key", "adj"): "chủ chốt, then chốt, quan trọng",
    ("land", "n"): "đất, đất liền, vùng đất",
    ("land", "v"): "hạ cánh; cập bến; đạt được",
    ("last", "adj"): "cuối cùng; vừa qua, trước",
    ("last", "v"): "kéo dài, tồn tại",
    ("left", "adj"): "bên trái; còn lại",
    ("left", "n"): "bên trái, phía trái",
    ("letter", "n"): "bức thư; chữ cái",
    ("level", "n"): "mức độ, cấp độ; trình độ; tầng",
    ("level", "adj"): "bằng phẳng, ngang bằng",
    ("line", "n"): "đường kẻ; hàng người; dòng chữ; tuyến",
    ("live", "v"): "sống, sinh sống",
    ("live", "adj"): "trực tiếp (phát sóng); còn sống",
    ("long", "adj"): "dài; lâu",
    ("long", "adv"): "lâu dài, trong thời gian dài",
    ("mark", "n"): "điểm số; dấu vết, ký hiệu",
    ("mark", "v"): "đánh dấu; chấm điểm",
    ("mind", "n"): "tâm trí, trí óc; ý định",
    ("mind", "v"): "phiền, ngại; chú ý, bận tâm",
    ("miss", "v"): "bỏ lỡ, trễ (xe); nhớ (ai đó); trượt",
    ("miss", "n"): "lần trượt, sự bỏ lỡ",
    ("model", "n"): "mô hình; mẫu; người mẫu",
    ("model", "v"): "làm mẫu; mô phỏng",
    ("move", "v"): "di chuyển; chuyển nhà; khiến cảm động",
    ("move", "n"): "bước đi, động thái; sự chuyển chỗ",
    ("note", "n"): "ghi chú; lời nhắc; tờ tiền; nốt nhạc",
    ("note", "v"): "ghi chép; lưu ý, nhận xét",
    ("object", "n"): "đồ vật, vật thể; mục tiêu; tân ngữ",
    ("object", "v"): "phản đối",
    ("open", "v"): "mở; khai trương, bắt đầu",
    ("open", "adj"): "mở cửa; cởi mở; còn bỏ ngỏ",
    ("part", "n"): "phần, bộ phận; vai diễn; vai trò",
    ("part", "v"): "chia tay, tách ra",
    ("pass", "v"): "vượt qua, thi đỗ; đi ngang; truyền",
    ("pass", "n"): "thẻ ra vào, vé; đèo",
    ("patient", "n"): "bệnh nhân",
    ("patient", "adj"): "kiên nhẫn",
    ("pay", "v"): "trả tiền, thanh toán; chú ý",
    ("pay", "n"): "tiền lương, thù lao",
    ("place", "n"): "nơi, địa điểm; vị trí",
    ("place", "v"): "đặt, để; xếp hạng",
    ("plan", "n"): "kế hoạch; sơ đồ",
    ("plan", "v"): "lập kế hoạch, dự định",
    ("plant", "n"): "cây, thực vật; nhà máy",
    ("plant", "v"): "trồng cây; gieo, đặt",
    ("post", "n"): "bài đăng; bưu điện; vị trí; cột",
    ("post", "v"): "đăng tải; gửi qua bưu điện",
    ("power", "n"): "quyền lực; sức mạnh; năng lượng, điện",
    ("present", "adj"): "có mặt; hiện tại",
    ("present", "n"): "món quà; hiện tại",
    ("present", "v"): "trình bày; trao tặng; giới thiệu",
    ("press", "v"): "ấn, nhấn; ép; thúc giục",
    ("press", "n"): "báo chí, truyền thông; máy ép",
    ("produce", "v"): "sản xuất; tạo ra",
    ("produce", "n"): "nông sản tươi sống",
    ("project", "n"): "dự án; đồ án học tập",
    ("project", "v"): "dự báo; trình chiếu; nhô ra",
    ("raise", "v"): "nâng lên; tăng; nuôi nấng; nêu ra; gây quỹ",
    ("raise", "n"): "sự tăng lương",
    ("range", "n"): "phạm vi, khoảng; dãy (núi); loạt sản phẩm",
    ("range", "v"): "dao động trong khoảng; sắp xếp",
    ("rate", "n"): "tỷ lệ; tốc độ; mức giá",
    ("rate", "v"): "đánh giá, xếp hạng",
    ("reach", "v"): "đạt tới, vươn tới; liên hệ; đến nơi",
    ("reach", "n"): "tầm với, phạm vi tiếp cận",
    ("reason", "n"): "lý do, nguyên nhân; lý trí",
    ("reason", "v"): "suy luận, lập luận",
    ("record", "n"): "kỷ lục; hồ sơ, ghi chép; bản thu",
    ("record", "v"): "ghi lại, thu âm, quay phim",
    ("rest", "n"): "sự nghỉ ngơi; phần còn lại",
    ("rest", "v"): "nghỉ ngơi; tựa vào",
    ("return", "v"): "quay lại, trở về; trả lại",
    ("return", "n"): "sự trở lại; lợi nhuận; vé khứ hồi",
    ("review", "v"): "ôn tập; xem xét lại; đánh giá",
    ("review", "n"): "bài đánh giá; sự ôn tập, rà soát",
    ("ring", "n"): "chiếc nhẫn; vòng tròn; tiếng chuông",
    ("ring", "v"): "reo, rung chuông; gọi điện",
    ("rise", "v"): "tăng lên, nổi lên; mặt trời mọc; đứng dậy",
    ("rise", "n"): "sự gia tăng; sự nổi lên",
    ("rock", "n"): "đá, tảng đá; nhạc rock",
    ("rock", "v"): "đung đưa, rung chuyển",
    ("roll", "v"): "lăn; cuộn lại",
    ("roll", "n"): "cuộn; bánh mì cuộn; danh sách điểm danh",
    ("room", "n"): "căn phòng; chỗ trống, không gian",
    ("round", "adj"): "tròn",
    ("round", "n"): "vòng (thi đấu); lượt",
    ("rule", "n"): "quy tắc, nội quy; sự cai trị",
    ("rule", "v"): "cai trị, thống trị; phán quyết",
    ("save", "v"): "tiết kiệm; cứu; lưu (tệp tin)",
    ("save", "n"): "pha cứu thua",
    ("scale", "n"): "quy mô; thang đo; cái cân; vảy cá",
    ("season", "n"): "mùa (trong năm); mùa giải",
    ("second", "n"): "giây (thời gian)",
    ("second", "adj"): "thứ hai; phụ",
    ("sense", "n"): "giác quan; cảm giác; ý nghĩa; lẽ phải",
    ("sense", "v"): "cảm nhận thấy, nhận ra",
    ("serve", "v"): "phục vụ; dọn (món ăn); đảm nhiệm",
    ("service", "n"): "dịch vụ; sự phục vụ; bảo dưỡng",
    ("share", "v"): "chia sẻ; dùng chung",
    ("share", "n"): "phần chia; cổ phần",
    ("sheet", "n"): "tờ (giấy); tấm trải giường; bảng tính",
    ("shift", "n"): "ca làm việc; sự chuyển dịch, thay đổi",
    ("shift", "v"): "chuyển dịch, thay đổi",
    ("shop", "n"): "cửa hàng, tiệm",
    ("shop", "v"): "mua sắm",
    ("shot", "n"): "phát bắn; cú sút; mũi tiêm; bức ảnh/cảnh quay",
    ("show", "v"): "cho thấy, chỉ ra; thể hiện; trình chiếu",
    ("show", "n"): "chương trình, buổi biểu diễn; triển lãm",
    ("side", "n"): "bên, phía; mặt; khía cạnh",
    ("sign", "n"): "dấu hiệu; biển báo; chữ ký",
    ("sign", "v"): "ký tên; ra hiệu",
    ("single", "adj"): "đơn, một mình; độc thân; lẻ",
    ("site", "n"): "địa điểm, công trường; trang web",
    ("size", "n"): "kích thước, cỡ, khổ",
    ("slip", "v"): "trượt chân; tuột; lén bỏ vào",
    ("slip", "n"): "cú trượt; sơ suất nhỏ; mẩu giấy",
    ("sound", "n"): "âm thanh, tiếng động",
    ("sound", "v"): "nghe có vẻ; phát ra âm thanh",
    ("sound", "adj"): "hợp lý, vững chắc; khỏe mạnh",
    ("source", "n"): "nguồn, nguồn gốc; tài liệu tham khảo",
    ("space", "n"): "không gian; chỗ trống; vũ trụ",
    ("spare", "adj"): "dư thừa, dự phòng; rảnh rỗi",
    ("spare", "v"): "dành ra (thời gian/tiền); tha cho",
    ("spirit", "n"): "tinh thần; khí thế; tâm hồn",
    ("spot", "n"): "vị trí, nơi; vết, đốm; mụn",
    ("spot", "v"): "phát hiện ra, nhận ra",
    ("spread", "v"): "lan rộng, lây lan; trải ra",
    ("spread", "n"): "sự lan rộng; phạm vi",
    ("stage", "n"): "giai đoạn; sân khấu",
    ("stamp", "n"): "con tem; con dấu",
    ("stamp", "v"): "dán tem; đóng dấu; dậm chân",
    ("star", "n"): "ngôi sao; người nổi tiếng",
    ("start", "v"): "bắt đầu, khởi động",
    ("start", "n"): "sự bắt đầu, điểm xuất phát",
    ("station", "n"): "nhà ga, trạm, đồn",
    ("stay", "v"): "ở lại; duy trì trạng thái",
    ("stay", "n"): "chuyến lưu trú, kỳ ở lại",
    ("step", "n"): "bước đi; bước (trong quy trình); bậc thang",
    ("step", "v"): "bước, giẫm",
    ("stick", "v"): "dán, dính; mắc kẹt; tuân thủ",
    ("stick", "n"): "cái gậy, que, thanh",
    ("still", "adv"): "vẫn, vẫn còn; tuy nhiên",
    ("still", "adj"): "yên lặng, bất động",
    ("stock", "n"): "hàng tồn kho; cổ phiếu; nguồn dự trữ",
    ("stop", "v"): "dừng lại; ngăn cản",
    ("stop", "n"): "điểm dừng, trạm xe",
    ("store", "n"): "cửa hàng; kho dự trữ",
    ("store", "v"): "lưu trữ, cất giữ",
    ("strain", "n"): "sự căng thẳng, áp lực; chủng (sinh học)",
    ("strain", "v"): "làm căng, cố quá sức; lọc",
    ("strike", "v"): "đánh, đập; tấn công; đình công; gây ấn tượng",
    ("strike", "n"): "cuộc đình công; đòn đánh",
    ("study", "v"): "học tập, nghiên cứu",
    ("study", "n"): "sự học, nghiên cứu; phòng học/làm việc",
    ("stuff", "n"): "đồ đạc, thứ, vật liệu",
    ("stuff", "v"): "nhồi, nhét đầy",
    ("subject", "n"): "môn học; chủ đề; đối tượng; chủ ngữ",
    ("subject", "adj"): "phụ thuộc vào; dễ chịu tác động",
    ("suit", "n"): "bộ com-lê, bộ đồ",
    ("suit", "v"): "phù hợp với, hợp với",
    ("support", "v"): "ủng hộ, hỗ trợ; chống đỡ; nuôi sống",
    ("support", "n"): "sự hỗ trợ, ủng hộ; chỗ dựa",
    ("surface", "n"): "bề mặt; vẻ bề ngoài",
    ("switch", "v"): "chuyển đổi; bật/tắt công tắc",
    ("switch", "n"): "công tắc; sự chuyển đổi",
    ("table", "n"): "cái bàn; bảng số liệu",
    ("target", "n"): "mục tiêu, chỉ tiêu; bia ngắm",
    ("target", "v"): "nhắm tới, hướng tới",
    ("term", "n"): "thuật ngữ; học kỳ; nhiệm kỳ; điều khoản",
    ("test", "n"): "bài kiểm tra, xét nghiệm, thử nghiệm",
    ("test", "v"): "kiểm tra, thử nghiệm",
    ("tie", "v"): "buộc, thắt; gắn kết; hòa điểm",
    ("tie", "n"): "cà vạt; mối liên kết; trận hòa",
    ("time", "n"): "thời gian; lần, lượt; thời điểm",
    ("tip", "n"): "mẹo hay; tiền boa; đầu mút",
    ("title", "n"): "tiêu đề, nhan đề; danh hiệu",
    ("top", "n"): "đỉnh, phần trên cùng; vị trí dẫn đầu",
    ("top", "adj"): "hàng đầu, cao nhất",
    ("touch", "v"): "chạm vào, sờ; làm cảm động",
    ("touch", "n"): "sự chạm; sự liên lạc",
    ("track", "n"): "đường ray, đường chạy; dấu vết; bản nhạc",
    ("track", "v"): "theo dõi, lần theo dấu vết",
    ("trade", "n"): "thương mại, buôn bán; nghề thủ công",
    ("trade", "v"): "trao đổi, buôn bán",
    ("treat", "v"): "đối xử; điều trị; chiêu đãi",
    ("treat", "n"): "món quà, sự chiêu đãi",
    ("trial", "n"): "sự thử nghiệm; phiên tòa xét xử",
    ("trip", "n"): "chuyến đi ngắn ngày",
    ("trip", "v"): "vấp ngã; làm sập (cầu dao)",
    ("trust", "n"): "sự tin tưởng, lòng tin",
    ("trust", "v"): "tin tưởng, tín nhiệm",
    ("type", "n"): "loại, kiểu, dạng",
    ("type", "v"): "gõ phím, đánh máy",
    ("unit", "n"): "đơn vị; bài học (chương); bộ phận",
    ("value", "n"): "giá trị",
    ("value", "v"): "coi trọng, đánh giá cao",
    ("view", "n"): "quan điểm, góc nhìn; quang cảnh",
    ("view", "v"): "xem, coi như, đánh giá",
    ("visit", "v"): "thăm, ghé thăm, tham quan",
    ("visit", "n"): "chuyến thăm, lượt truy cập",
    ("voice", "n"): "giọng nói; tiếng nói (ý kiến)",
    ("volume", "n"): "âm lượng; thể tích; tập (sách)",
    ("vote", "v"): "bỏ phiếu, bầu chọn",
    ("vote", "n"): "phiếu bầu; cuộc bỏ phiếu",
    ("waste", "n"): "rác thải, chất thải; sự lãng phí",
    ("waste", "v"): "lãng phí, phí phạm",
    ("wave", "n"): "con sóng; đợt, làn sóng; cái vẫy tay",
    ("wave", "v"): "vẫy tay; phấp phới",
    ("way", "n"): "cách thức, phương pháp; con đường; hướng",
    ("wear", "v"): "mặc, mang, đeo; bị mòn",
    ("weight", "n"): "trọng lượng, cân nặng; gánh nặng",
    ("well", "adv"): "tốt, giỏi, kỹ lưỡng",
    ("well", "adj"): "khỏe mạnh, ổn",
    ("well", "n"): "cái giếng",
    ("word", "n"): "từ, từ ngữ; lời nói",
    ("yield", "v"): "mang lại (kết quả/lợi nhuận); nhường đường",
    ("yield", "n"): "sản lượng, năng suất",
    ("measure", "n"): "biện pháp, phương sách; sự đo lường",
    ("sustainable", "adj"): "bền vững (không làm cạn kiệt tài nguyên)",
    ("implement", "v"): "thực hiện, triển khai (kế hoạch, chính sách)",
    ("assess", "v"): "đánh giá (năng lực, mức độ, chất lượng)",
    ("however", "conj"): "tuy nhiên, tuy thế, tuy vậy",
    ("finding", "n"): "kết quả nghiên cứu, phát hiện",
    ("medical", "adj"): "thuộc y tế, y học",
    ("diverse", "adj"): "đa dạng, gồm nhiều loại khác nhau",
    ("fitness", "n"): "thể lực, sự sung sức; sự phù hợp",
    ("capital", "n"): "thủ đô, thủ phủ; nguồn vốn",
    ("flight", "n"): "chuyến bay, sự bay",
    ("section", "n"): "phần, mục, khu vực",
    ("region", "n"): "vùng, khu vực, miền",
    ("contact", "v"): "liên hệ, liên lạc với",
    ("camp", "n"): "trại, khu cắm trại",
    ("club", "n"): "câu lạc bộ, hội nhóm",
    ("affect", "v"): "ảnh hưởng đến, tác động đến",
    ("effect", "n"): "tác động, ảnh hưởng, hiệu quả, kết quả",
    ("environment", "n"): "môi trường, môi trường sống",
    ("application", "n"): "đơn ứng tuyển, hồ sơ xin việc; sự áp dụng; ứng dụng",
    ("army", "n"): "quân đội, lực lượng lục quân",
    ("flag", "n"): "lá cờ, quốc kỳ; dấu hiệu đánh dấu",
    ("office", "n"): "văn phòng, phòng làm việc; cơ quan",
    ("bias", "n"): "thiên kiến, sự thiên vị; độ chệch",
    ("culture", "n"): "văn hóa; sự nuôi cấy (vi sinh)",
    ("award", "n"): "giải thưởng, phần thưởng",
    ("artifact", "n"): "hiện vật lịch sử, di vật",
    ("assignment", "n"): "bài tập được giao; nhiệm vụ, sự phân công",
    ("link", "v"): "kết nối, liên kết",
    ("link", "n"): "mối liên hệ, liên kết; đường dẫn",
    ("math", "n"): "môn toán, toán học",
    ("wonderful", "adj"): "tuyệt vời, kỳ diệu",
    ("fly", "v"): "bay; đi máy bay; thả (diều)",
    ("hide", "v"): "trốn, ẩn nấp; giấu giếm",
    ("kid", "n"): "đứa trẻ, trẻ con",
    ("guard", "n"): "người bảo vệ, lính gác; sự canh gác",
    ("episode", "n"): "tập (phim, chương trình); giai đoạn, tình tiết",
    ("clock", "n"): "đồng hồ",
    ("feeling", "n"): "cảm giác, cảm xúc",
    ("hat", "n"): "cái mũ, nón",
    ("coach", "n"): "huấn luyện viên; xe khách đường dài",
    ("broadcast", "v"): "phát sóng, truyền hình, truyền thanh",
    ("pulse", "n"): "nhịp mạch (động mạch); xung nhịp",
    ("split", "n"): "sự chia rẽ, sự tách ra; vết nứt",
    ("sensitive", "adj"): "nhạy cảm; dễ bị tổn thương",
    ("trigger", "n"): "tác nhân kích hoạt; cò súng",
    ("list", "n"): "danh sách, bảng liệt kê",
    ("list", "v"): "liệt kê, lập danh sách",
    ("buy", "v"): "mua, mua sắm",
    ("information", "n"): "thông tin, tin tức, dữ liệu",
    ("web", "n"): "mạng lưới, trang web; mạng nhện",
    ("click", "n"): "cú nhấp chuột; tiếng lách cách",
    ("click", "v"): "nhấp chuột; kêu lách cách",
    ("back", "adj"): "phía sau; quay trở lại; quá hạn",
    ("like", "conj"): "như, giống như (khẩu ngữ)",
    ("like", "v"): "thích, ưa thích",
    ("now", "conj"): "bây giờ khi, xét thấy rằng (now that)",
    ("data", "n"): "dữ liệu, số liệu, dữ kiện",
    ("than", "conj"): "hơn (dùng trong câu so sánh)",
    ("in", "adv"): "ở bên trong; ở nhà",
    ("on", "adv"): "tiếp tục; đang bật/hoạt động",
    ("up", "adv"): "lên, ở trên; dậy, thức dậy",
    ("there", "adv"): "ở đó, tại đó",
    ("this", "det"): "này (chỉ đối tượng ở gần)",
    ("been", "v"): "đã từng, đã ở (quá khứ phân từ của 'be')",
    ("would", "v"): "sẽ, đã từng (quá khứ/điều kiện của 'will')",
}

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
    "agriculture", "crop", "soil", "harvest", "irrigation", "remote", "burnout",
    "stress", "anxiety", "sleep", "immune", "symptom", "patient", "clinic",
    "hospital", "diet", "exercise", "habit", "teenager", "adolescent",
    "generation", "elderly", "lifespan", "device", "software", "hardware",
    "network", "platform", "sensor", "robot", "data", "virtual", "reality",
    "screen", "addiction", "academic", "university", "college", "degree",
    "tuition", "lecture", "seminar", "assignment", "deadline", "feedback",
    "skill", "knowledge", "talent", "potential", "confidence", "discipline",
    "motivation", "curiosity", "creativity", "critical", "logical",
    "independent", "dependable", "accurate", "complex", "diverse", "global",
    "local", "domestic", "international", "cultural", "social", "environmental",
    "financial", "commercial", "industrial", "scientific", "medical",
    "educational", "psychological", "emotional", "physical", "annual", "recent",
    "current", "previous", "future", "major", "minor", "primary", "secondary",
    "widespread", "rare", "common", "unique", "typical", "similar", "distinct",
    "relevant", "appropriate", "adequate", "sufficient", "excessive",
    "affordable", "accessible", "available", "reliable", "vulnerable", "aware",
    "awareness", "capable", "eligible", "willing", "eager", "reluctant",
    "optimistic", "pessimistic", "skeptical", "neutral", "objective",
    "subjective", "vivid", "subtle", "explicit", "implicit", "literally",
    "virtually", "significantly", "substantially", "dramatically", "sharply",
    "steadily", "rapidly", "merely", "solely", "largely", "mostly", "partly",
    "entirely", "rarely", "seldom", "frequently", "annually", "initially",
    "gradually", "sensitive",
    "eventually", "ultimately", "previously", "currently", "meanwhile",
    "instead", "otherwise", "likewise", "similarly", "nonetheless", "hence",
    "thus", "throughout", "beyond", "within", "towards", "among", "between",
    "across", "during", "until", "unless", "whether", "because", "since",
    "while", "before", "after", "though", "once", "corridor", "permeable",
    "pavement", "shade", "shaded", "heat", "island", "planner", "drainage",
    "flash", "rainwater", "coastal", "mangrove", "wetland", "glacier", "erosion",
    "wildfire", "reservoir", "scarcity", "pollutant", "toxic", "biodegradable",
    "compost", "subsidy", "tariff", "consumer", "producer", "wage", "salary",
    "debt", "loan", "credit", "pension", "retail", "export", "import", "trade",
    "sector", "industry", "manufacturing", "service", "tourism", "artifact",
    "museum", "festival", "custom", "dialect", "bilingual", "fluent", "fluency",
    "accent", "grammar", "vocabulary", "context", "passage", "paragraph",
    "sentence", "clause", "phrase", "author", "reader", "audience", "tone",
    "purpose", "argument", "claim", "detail", "summary", "inference", "contrast",
    "internet", "english",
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
    "europe", "asia", "africa", "america", "american", "french",
    "german", "chinese", "japanese", "vietnamese", "russian", "spanish", "indian",
    "italian", "british", "christian", "muslim", "catholic", "jewish", "bible",
    "google", "facebook", "tv", "cd", "dvd", "pc", "ad", "uk", "us",
    "usa", "un", "eu", "am", "pm", "id", "no", "vs",
}

BAD_DEF_PREFIX_RE = re.compile(
    r"^\s*\(?\s*(?:#|xem\s+|như\s+|viết tắt|dạng\s+|quá khứ|phân từ|số nhiều|"
    r"tên riêng|tiếng lóng|ngôi thứ|so sánh hơn|so sánh nhất)",
    re.IGNORECASE,
)

DOMAIN_TAG_RE = re.compile(
    r"\(\s*(?:y\s*học|toán\s*học|vật\s*l[íý]|h[oó]a\s*học|sinh\s*học|địa\s*l[íý]|"
    r"thực\s*vật|động\s*vật|điện\s*tử|quân\s*sự|hàng\s*hải|thể\s*dục|thể\s*thao|"
    r"bóng\s*chày|bóng\s*đá|bóng\s*chuyền|quần\s*vợt|cờ\s*vua|âm\s*nhạc|hội\s*họa|kiến\s*trúc|"
    r"tôn\s*giáo|kinh\s*thánh|thần\s*thoại|pháp\s*luật|pháp\s*lý|từ\s*cổ|cổ|hiếm|thông\s*tục|"
    r"từ\s*lóng|tiếng\s*lóng|mỹ|anh|úc|scotland|nhi\s*ngữ|mỉa\s*mai|khẩu\s*ngữ|"
    r"nghĩa\s*bóng|nghĩa\s*đen|đùa|thân\s*mật|thường|cũng|viết\s*tắt|dùng\s*như|phó\s*từ|"
    r"giải\s*phẫu|kỹ\s*thuật|cơ\s*khí|nông\s*nghiệp|đánh\s*bài|sân\s*khấu|triết\s*học|ngôn\s*ngữ|"
    r"in\s*ấn|dệt|may|thợ\s*mộc|xây\s*dựng|thiên\s*văn|khí\s*tượng|hàng\s*không|"
    r"máy\s*tính|tin\s*học|phần\s*mềm|kế\s*toán|thương\s*mại|tài\s*chính|tâm\s*l[íý])[^()]*\)",
    re.IGNORECASE,
)

SPECIALTY_PENALTY_RE = re.compile(
    r"(?:\(\s*(?:bóng\s*chày|bóng\s*đá|bóng\s*chuyền|quần\s*vợt|cờ\s*vua|đánh\s*bài|"
    r"cờ\s*bạc|xúc\s*xắc|mỹ|úc|scotland|từ\s*cổ|từ\s*lóng|tiếng\s*lóng|thông\s*tục|"
    r"hiếm|kinh\s*thánh|thần\s*thoại|nhi\s*ngữ|giải\s*phẫu|đùa|quân\s*sự|pháp\s*luật|"
    r"pháp\s*lý|hàng\s*hải|tôn\s*giáo|dệt|mỏ|săn\s*bắn|câu\s*cá|thơ|văn\s*chương|"
    r"ngữ\s*pháp|kế\s*toán|địa\s*chất|lâm\s*nghiệp|khí\s*tượng|tin\s*học|cơ\s*sở\s*dữ\s*liệu|"
    r"luyện\s*kim|nấu\s*rượu|bia|y\s*học\s*cổ|từ\s*ghép|pháo\s*binh)|"
    r"\b(?:sql|gis|truy\s*vấn|chuyền\s*hai|bóng\s*chuyền|thời\s*tiết\s*nguy\s*hiểm|"
    r"quần\s*thể\s*cây|đối\s*tượng\s*dạng\s*điểm|đóng\s*hộp|lọc\s*bia|dòng\s*tu|"
    r"mưng\s*mủ|trò\s*chơi\s*trẻ\s*con|trinh\s*nữ|sớm\s*pha|buộc\s*chì|công\s*cụ\s*đá|"
    r"nguyên\s*mẫu\s*đúc|pháo\s*vào\s*bãi|tuyên\s*án|bịt\s*lỗ|điều\s*lệ\s*đóng|"
    r"bộ\s*phận\s*sinh\s*dục|dương\s*vật|âm\s*đạo|tinh\s*hoàn|kinh\s*nguyệt)\b)",
    re.IGNORECASE,
)

PLUS_TAG_RE = re.compile(r"\(\s*\+[^()]*\)")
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


def normalize_ipa(raw: str) -> str:
    s = raw.strip()
    if not s:
        return ""
    if not s.startswith("/"):
        s = "/" + s.strip("[]")
    if not s.endswith("/"):
        s = s.rstrip("[]") + "/"
    s = s.replace("(r)", "r").replace("ɫ", "l").replace("ɹ", "r")
    if VALID_IPA_RE.match(s):
        return s
    return ""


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
            first_ipa = normalize_ipa(raw_ipa.split(",")[0].strip())
            if first_ipa and w not in ipa_map:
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
                variants = [v.strip().lower() for v in raw_hw.split("/")]
                lemma = next((v for v in variants if VALID_LEMMA_RE.match(v) or v in {"a", "i"}), None)
                if not lemma or lemma in BLOCKED_WORDS:
                    continue
                key = (lemma, short_pos)
                if key in SKIP_LEMMA_POS:
                    continue
                if key not in out or order[level] < order[out[key]]:
                    out[key] = level

    ingest(cefrj_path)
    ingest(octanove_path)
    return out


def _split_top_level_semicolons(text: str) -> list[str]:
    parts: list[str] = []
    depth = 0
    start = 0
    for idx, ch in enumerate(text):
        if ch == "(":
            depth += 1
        elif ch == ")" and depth > 0:
            depth -= 1
        elif ch == ";" and depth == 0:
            chunk = text[start:idx].strip(" ;,.-:\"'")
            if chunk:
                parts.append(chunk)
            start = idx + 1
    tail = text[start:].strip(" ;,.-:\"'")
    if tail:
        parts.append(tail)
    return parts


def _has_balanced_parens(text: str) -> bool:
    depth = 0
    for ch in text:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth < 0:
                return False
    return depth == 0


def _strip_broken_parens(text: str) -> str:
    """Iteratively remove empty/artifact parentheticals and any unbalanced trailing parens."""
    prev = None
    while prev != text:
        prev = text
        text = DOMAIN_TAG_RE.sub("", text)
        text = PLUS_TAG_RE.sub("", text)
        text = re.sub(r"\(\s*(?:&|và|,|;|/|\+|\s)*\s*\)", "", text)
        text = re.sub(r"\(\s*\([^()]*\)\s*[^()]*\)", "", text)
        text = re.sub(r"\(\s+", "(", text)
        text = re.sub(r"\s+\)", ")", text)
        text = re.sub(r"\s+", " ", text)
    # Remove any trailing unmatched '(' segment if still unbalanced
    if not _has_balanced_parens(text):
        # Drop any complete trailing/broken parenthetical content
        text = re.sub(r"\([^)]*$", "", text).strip()
        text = text.replace("(", "").replace(")", "")
    text = re.sub(r"\s+", " ", text).strip(" ;,.-:\"'&")
    # Clean stray dangling "&" or double punctuation
    text = re.sub(r"\s*&\s*$", "", text).strip(" ;,.-:\"'")
    return text


def clean_definition(raw: str) -> str:
    text = html.unescape(raw).strip()
    if not text or BAD_DEF_PREFIX_RE.match(text):
        return ""
    lowered = text.lower()
    if "(như)" in lowered or text.startswith("(= ") or "http://" in lowered or "https://" in lowered:
        return ""
    text = HTML_TAG_RE.sub("", text)
    text = _strip_broken_parens(text)

    if len(text) > 78:
        parts = _split_top_level_semicolons(text)
        kept: list[str] = []
        total = 0
        for p in parts:
            if len(p) > 54 or not _has_balanced_parens(p):
                continue
            if total + len(p) <= 68 or not kept:
                kept.append(p)
                total += len(p) + 2
            else:
                break
        text = "; ".join(kept)

    text = _strip_broken_parens(text)
    if not text or len(text) < 2 or len(text) > 85:
        return ""
    if any(ch in text for ch in "[]{}#<>") or "((" in text or "& )" in text or "( " in text or " )" in text:
        return ""
    if not _has_balanced_parens(text):
        return ""
    if text[0].isupper() and (len(text) == 1 or text[1].islower()):
        text = text[0].lower() + text[1:]
    return text


def pick_best_vietnamese_meaning(rows: Iterable[tuple[int, str, str]]) -> str:
    """Choose 1-2 clean Vietnamese glosses strictly respecting primary wd.id ordering.

    Never lets later domain-curated rows (wd_id >= 620000) unconditionally beat
    the primary dictionary headword sense at order_idx == 0.
    """
    scored: list[tuple[int, int, str]] = []
    seen_norm: set[str] = set()
    for order_idx, (wd_id, _, raw_def) in enumerate(rows):
        if not raw_def:
            continue
        penalty = 0
        if SPECIALTY_PENALTY_RE.search(raw_def):
            penalty += 90
        if raw_def.strip().startswith("(") and not PLUS_TAG_RE.match(raw_def.strip()):
            penalty += 40
        if "((" in raw_def:
            penalty += 25
        # Only give a tiny tie-breaker nudge to clean modern academic rows AFTER
        # checking they aren't jargon, and never strong enough to beat a clean primary sense.
        is_modern_clean = wd_id >= 620000 and raw_def[0].islower() and penalty == 0
        order_cost = min(order_idx * 12, 84) + (0 if order_idx == 0 else (4 if is_modern_clean else 10))
        cleaned = clean_definition(raw_def)
        if not cleaned:
            continue
        first_clause = _split_top_level_semicolons(cleaned)[0].split(",")[0].strip()
        if len(first_clause) < 2:
            continue
        norm = first_clause.lower()
        if norm in seen_norm:
            continue
        seen_norm.add(norm)
        if re.fullmatch(r"[a-zA-Z\s'-]+", cleaned):
            continue
        length_cost = max(0, len(cleaned) - 52) // 4
        paren_cost = 10 if "(" in cleaned else 0
        score = penalty + order_cost + length_cost + paren_cost
        scored.append((score, order_idx, cleaned))
    if not scored:
        return ""
    scored.sort(key=lambda item: (item[0], item[1]))
    best = scored[0][2]
    if len(best) <= 36 and len(scored) > 1:
        for cand_score, _, cand in scored[1:4]:
            if cand_score > 45:
                continue
            second = _split_top_level_semicolons(cand)[0].strip()
            second_first = second.split(",")[0].strip().lower()
            if (
                second_first
                and second_first not in best.lower()
                and best.split(",")[0].strip().lower() not in second.lower()
                and len(best) + len(second) + 2 <= 74
                and _has_balanced_parens(second)
            ):
                best = f"{best}; {second}"
                break
    return best


def assert_clean_entries(entries: list[dict[str, str]]) -> None:
    """Hard QA assertion guaranteeing zero markup or parenthetical artifacts."""
    seen: set[tuple[str, str]] = set()
    for e in entries:
        lemma = e["lemma"]
        pos = e["pos"]
        ipa = e["ipa"]
        m = e["meaningVi"]
        key = (lemma.lower(), pos.lower())
        assert key not in seen, f"Duplicate entry: {key}"
        seen.add(key)
        assert VALID_IPA_RE.match(ipa), f"Invalid IPA on {key}: {ipa!r}"
        assert "ɫ" not in ipa and "ɹ" not in ipa, f"Unnormalized IPA on {key}: {ipa!r}"
        assert m.strip(), f"Empty meaningVi on {key}"
        assert _has_balanced_parens(m), f"Unbalanced parens on {key}: {m!r}"
        for bad in ("((", "& )", "( ", " )", "<", ">", "{", "}", "[", "]", "#"):
            assert bad not in m, f"Artifact {bad!r} in {key}: {m!r}"
    present_lemmas = {e["lemma"] for e in entries}
    for req in ("a", "an", "the", "at", "who", "are", "can", "will", "may"):
        assert req in present_lemmas, f"Missing required core lemma: {req!r}"


def build_glossary(cache_dir: Path, output_path: Path, target_count: int) -> dict[str, object]:
    paths = download_sources(cache_dir)
    ipa_dict = load_ipa_dict(paths["en_US.txt"])
    freq_ranks = load_frequency_ranks(paths["google-10000.txt"])
    cefr_map = load_cefr_candidates(paths["cefrj-1.5.csv"], paths["octanove-c1c2.csv"])

    # Guarantee essential function words and curated override keys exist in candidates.
    for lemma, pos, _, level in CORE_FUNCTION_SPECS:
        cefr_map[(lemma, pos)] = level
    for (lemma, pos) in CORE_LEARNER_OVERRIDES:
        if (lemma, pos) not in cefr_map and (lemma, pos) not in SKIP_LEMMA_POS:
            cefr_map[(lemma, pos)] = "B1"

    for word in sorted(ACADEMIC_PRIORITY_LEMMAS):
        if word in BLOCKED_WORDS or not VALID_LEMMA_RE.match(word):
            continue
        if not any(k[0] == word for k in cefr_map):
            cefr_map[(word, "AUTO")] = "B2"

    # Prefer conjunction sense for "however" over adverbial archaic wording.
    cefr_map[("however", "conj")] = "B1"
    cefr_map.pop(("however", "adv"), None)

    core_function_keys = {(l, p) for l, p, _, _ in CORE_FUNCTION_SPECS}
    core_function_ipa = {l: ipa for l, _, ipa, _ in CORE_FUNCTION_SPECS}
    heterograph_ipa_overrides: dict[tuple[str, str], str] = {
        ("lead", "v"): "/ˈlid/",
        ("lead", "n"): "/ˈlid/",
        ("close", "v"): "/ˈkloʊz/",
        ("close", "adj"): "/ˈkloʊs/",
        ("live", "v"): "/ˈlɪv/",
        ("live", "adj"): "/ˈlaɪv/",
        ("reading", "n"): "/ˈridɪŋ/",
    }
    level_bonus = {"B2": 0, "B1": 150, "A2": 250, "A1": 350, "C1": 700, "C2": 3000}

    def priority_key(item: tuple[tuple[str, str], str]) -> tuple[int, int, str, str]:
        (lemma, pos), level = item
        if (lemma, pos) in core_function_keys:
            tier = 0
        elif (lemma, pos) in CORE_LEARNER_OVERRIDES:
            tier = 1
        elif lemma in ACADEMIC_PRIORITY_LEMMAS:
            tier = 2
        else:
            tier = 3
        rank = freq_ranks.get(lemma, 12500)
        return (tier, rank + level_bonus.get(level, 2500), lemma, pos)

    ordered_candidates = sorted(cefr_map.items(), key=priority_key)

    con = sqlite3.connect(str(paths["dictionary_en_vi.db"]))
    cur = con.cursor()

    def lookup_ipa(lemma: str, short_pos: str, word_id: int | None) -> str:
        if (lemma, short_pos) in heterograph_ipa_overrides:
            return heterograph_ipa_overrides[(lemma, short_pos)]
        if lemma in core_function_ipa:
            return core_function_ipa[lemma]
        ipa = ipa_dict.get(lemma, "")
        if ipa:
            return ipa
        if word_id is not None:
            ipa_rows = cur.execute(
                "SELECT ipa, region FROM pronunciations WHERE word_id = ?",
                (word_id,),
            ).fetchall()
            ipa_rows.sort(
                key=lambda r: 0
                if (r[1] or "").lower() in {"us", "name", "en-us"}
                else (1 if (r[1] or "").lower() in {"uk", "bre", "en-gb"} else 2)
            )
            for raw_ipa, _ in ipa_rows:
                norm = normalize_ipa(raw_ipa)
                if norm:
                    return norm
        return ""

    def lookup_db(lemma: str, short_pos: str) -> tuple[str, str, str]:
        row = cur.execute("SELECT id FROM words WHERE word = ? AND lang_code = 'en'", (lemma,)).fetchone()
        word_id = row[0] if row else None

        # Use curated core learner override whenever defined for this exact (lemma, pos).
        if short_pos != "AUTO" and (lemma, short_pos) in CORE_LEARNER_OVERRIDES:
            ipa = lookup_ipa(lemma, short_pos, word_id)
            if ipa:
                return (short_pos, ipa, CORE_LEARNER_OVERRIDES[(lemma, short_pos)])

        if word_id is None:
            return ("", "", "")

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
            pos_counts: dict[str, int] = {}
            for _, rpos, _ in def_rows:
                for sp, allowed in SHORT_TO_DB_POS.items():
                    if sp in {"n", "v", "adj", "adv", "prep", "conj"} and rpos in allowed:
                        pos_counts[sp] = pos_counts.get(sp, 0) + 1
            if not pos_counts:
                return ("", "", "")
            chosen_pos = max(pos_counts.items(), key=lambda kv: kv[1])[0]
            if (lemma, chosen_pos) in CORE_LEARNER_OVERRIDES:
                ipa = lookup_ipa(lemma, chosen_pos, word_id)
                if ipa:
                    return (chosen_pos, ipa, CORE_LEARNER_OVERRIDES[(lemma, chosen_pos)])

        if (lemma, chosen_pos) in SKIP_LEMMA_POS:
            return ("", "", "")

        allowed_db_pos = SHORT_TO_DB_POS.get(chosen_pos, set())
        matched_rows = [(wd_id, p, d) for wd_id, p, d in def_rows if p in allowed_db_pos]
        if not matched_rows:
            return ("", "", "")
        meaning = pick_best_vietnamese_meaning(matched_rows)
        if not meaning:
            return ("", "", "")
        ipa = lookup_ipa(lemma, chosen_pos, word_id)
        if not ipa:
            return ("", "", "")
        return (chosen_pos, ipa, meaning)

    entries: list[dict[str, str]] = []
    seen_keys: set[tuple[str, str]] = set()
    pos_per_lemma: dict[str, int] = {}

    for (lemma, pos), level in ordered_candidates:
        if len(entries) >= target_count:
            break
        if (lemma, pos) in SKIP_LEMMA_POS:
            continue
        # Allow up to 3 POS only for curated polysemous core lemmas (e.g., right/light/well), 2 otherwise.
        max_pos = 3 if any((lemma, p) in CORE_LEARNER_OVERRIDES for p in ("n", "v", "adj", "adv")) else 2
        if pos_per_lemma.get(lemma, 0) >= max_pos:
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
    assert_clean_entries(entries)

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
            "google-10000-english (MIT). Core polysemous learner gloss overrides authored for LexiVACT."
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
    parser.add_argument("--target-count", type=int, default=2980)
    args = parser.parse_args()

    payload = build_glossary(args.cache_dir, args.output, args.target_count)
    entries = payload["entries"]
    assert isinstance(entries, list)

    pos_counts = Counter(e["pos"] for e in entries)
    cefr_counts = Counter(e["cefrLevel"] for e in entries)
    print(f"Wrote {len(entries)} entries to {args.output}")
    print(f"POS breakdown: {dict(pos_counts.most_common())}")
    print(f"CEFR breakdown: {dict(sorted(cefr_counts.items()))}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
