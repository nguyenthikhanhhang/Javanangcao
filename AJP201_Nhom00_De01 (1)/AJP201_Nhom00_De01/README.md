# AJP201 – Đề tài 01: Quản lý thư viện sách mini (máy chủ TCP đa luồng)

Yêu cầu: JDK 17 trở lên, chỉ dùng thư viện chuẩn.

## Biên dịch và đóng gói
```
javac -encoding UTF-8 -d out $(find src -name '*.java')
jar --create --file thuvien.jar --main-class vn.dau.thuvien.Main -C out .
```
(Windows PowerShell: `javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName`)

## Chạy máy chủ
```
java -jar thuvien.jar [cong=5000] [thuMucDuLieu=data] [chuKyQuetGiay=60]
```
Lần đầu dùng thư mục `data/` kèm theo (24 sách, 12 độc giả mẫu). Dữ liệu được lưu
khi tắt máy chủ (Ctrl+C) và mỗi 30 giây; nhật ký ở `data/nhatky.log`.

## Chạy máy khách (mở nhiều cửa sổ)
```
java -cp thuvien.jar vn.dau.thuvien.mang.MayKhach localhost 5000
```
Gõ `HELP` để xem lệnh: `TIM`, `MUON`, `TRA`, `PHIEU`, `DATTRUOC`, `TOP`, `QUAHAN`,
`THEM`, `THEMDG`, `TUA`, `NGAY`, `NHATKY`, `QUIT`.
Thử quá hạn không phải chờ: `TUA 20` rồi `QUAHAN`.

## Kiểm thử và thí nghiệm
```
java -cp out vn.dau.thuvien.kiemthu.KiemThu      # 26 phép kiểm
java -cp out vn.dau.thuvien.kiemthu.ThiNghiem    # TN1-TN3, ~1 phút
```
Kết quả đã chạy: `docs/ket-qua-thi-nghiem.txt`, `docs/phien-demo.txt`.

## Cấu trúc
`model` (Sach, DocGia, PhieuMuon, enum) · `core` (ThuVien, TieuChi, NhatKy, CSV) ·
`mang` (MayChu, GiaoThuc, MayKhach) · `kiemthu`. Báo cáo LaTeX: `bao-cao/`
(`latexmk -xelatex bao-cao.tex`).
