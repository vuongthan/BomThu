package vn.family.bomthu;

import java.util.List;

/** Đầu vào của game (tay cầm, remote). Tách khỏi Android để chạy thử logic trên máy tính. */
interface Controls {
    int NONE = -1, UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    int[] DX = {0, 1, 0, -1};
    int[] DY = {-1, 0, 1, 0};

    /** Loại sự kiện: 0..3 là bấm hướng, còn lại là nút. */
    int EV_ACTION = 10, EV_BACK = 11, EV_START = 12;

    /** Hai hướng (không phải NONE) vuông góc với nhau. */
    static boolean perpendicular(int a, int b) {
        return a != NONE && b != NONE && ((a ^ b) & 1) != 0;
    }

    /** Lấy các lần bấm nút kể từ lần gọi trước: mỗi phần tử là {deviceId, loại}. */
    List<int[]> drain();

    /** Hướng đang giữ của một tay cầm, hoặc NONE. */
    int heldDir(int deviceId);

    /**
     * Một hướng vuông góc với primaryBlocked cũng đang được giữ (ưu tiên lần bấm mới hơn), dùng khi
     * primaryBlocked bị tường, hộp hoặc bom chặn. Trả về NONE nếu không có.
     */
    int heldDirFallback(int deviceId, int primaryBlocked);

    /** Tay cầm này còn đang kết nối không. */
    boolean hasDevice(int id);
}
