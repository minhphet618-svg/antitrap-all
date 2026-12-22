# AntiTrap

Addon Meteor Client cho Minecraft 1.21.11, Fabric Loader và Java 21. Module `anti-trap` kết hợp các cơ chế cứu hộ; từng cơ chế có công tắc riêng và không gửi pearl nếu không tìm được điểm đáp/hướng ném khả thi.

## Cơ chế

- **Void Save**: chỉ xử lý khi đang rơi nhanh, ở dưới ngưỡng Y và không có sàn an toàn ngay bên dưới; tìm block đáp trong phạm vi pearl.
- **Anti Armor Trap**: yêu cầu Armor Stand ở sát người chơi cùng với va chạm và đứng kẹt đủ lâu; chỉ ném theo lối thoát thông thoáng có vật cản để pearl chạm tới.
- **Anti World Border**: chỉ kích hoạt khi bị đẩy gần mép, đã ra ngoài hoặc bị kẹt tại mép; ưu tiên vị trí đáp nằm bên trong border.
- **Anti Cobweb Trap**: chờ số tick cấu hình, sau đó thử pearl; nếu không có hướng an toàn thì đào Cobweb hiện tại.
- **Auto Escape**: dùng chung cooldown để tránh các cơ chế ném pearl xung đột; có thể đóng màn hình đang mở trước khi thoát. Khi không có pearl, tùy chọn có thể đào Crafting Table sát người làm dự phòng.

## Build

```sh
./gradlew --stop
./gradlew --refresh-dependencies clean build
```

GitHub Actions build remapped JAR, xác minh `fabric.mod.json` và class của module, rồi đính kèm `AntiTrap.jar`, build log và test reports (nếu có) vào artifact của workflow run. Module không thể được kiểm thử tương tác trực tiếp trong Minecraft client từ môi trường build.
