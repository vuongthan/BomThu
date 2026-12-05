# Bom Thú – game đặt bom cho hai bố con

Game đặt bom kiểu cổ điển, nhìn từ trên xuống, nhân vật là **Mèo, Gấu, Thỏ, Ếch**. Chơi bằng tay cầm Bluetooth trên H3.

## Chế độ chơi
- **Hai người đấu nhau**: Người 1 (Mèo) đấu Người 2 (Gấu).
- **Hai người hợp sức đánh máy**: Mèo + Gấu cùng phe, đấu Thỏ + Ếch do máy điều khiển.
- **Một người đấu với máy**: Mèo đấu Thỏ và Ếch.
- **Độ khó của máy**: Dễ (máy phản xạ chậm, ít đánh) hoặc Vừa.

## Luật
- Bom nổ sau khoảng 2,6 giây, lửa lan theo hình chữ thập.
- Phá hộp quà để tìm đồ: **quả bom nước** (thêm 1 bom), **bình nước phép** (nổ xa hơn), **giày trượt** (chạy nhanh hơn), **khiên bảo vệ** (đỡ được một lần dính lửa), **giày đá bom** (đi đụng vào bom để đá nó trượt đi), và **túi kho báu** (thêm cả 1 bom lẫn tầm nổ).
- Dính lửa sẽ bị **nhốt trong bong bóng** 5 giây: đồng đội chạm vào để cứu, đối thủ chạm vào là vỡ bong bóng (thua).
- **40 giây cuối: mưa bom** rơi từ trên trời, càng về cuối càng dày.
- Mỗi ván tối đa 3 phút. Đội còn lại cuối cùng thắng.

## Điều khiển
| Nút | Tác dụng |
|---|---|
| Cần trái / D-pad | Di chuyển |
| A (hoặc X, Y, L1, R1) | Đặt bom / chọn |
| START | Tạm dừng |
| B | Quay lại |

Người chọn chế độ ở menu là **Người 1**. Ở chế độ hai người, tay cầm thứ hai bấm **A** để vào làm **Người 2**. Remote máy chiếu cũng dùng được như một tay cầm.

## Cài đặt
```bash
adb install -r BomThu-1.0.N.apk
```
Game ký bằng khóa cố định trong `keystore/`, nên các bản sau cài đè lên được, không cần gỡ.

## Build và số phiên bản
Mỗi lần đẩy code lên, GitHub Actions tự build. Vào tab **Actions**, chọn bản build mới nhất, tải gói **BomThu-1.0.N** ở mục Artifacts.

Số phiên bản có dạng **1.0.N**, trong đó **N** là số thứ tự lần build, tự tăng mỗi lần sửa. Số này có ở:
- tên gói tải về và tên file APK (`BomThu-1.0.N.apk`),
- góc trên bên phải màn hình menu và màn hình tạm dừng ("Bản 1.0.N"),
- thông tin ứng dụng trong Cài đặt của máy.

Muốn đổi số đầu (1.1, 2.0…) thì sửa `baseVersion` trong `app/build.gradle`.
