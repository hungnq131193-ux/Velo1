package com.velo.browser;

import java.util.List;

public class UiContractTest {
    public static void main(String[] args) {
        // Verify Overflow Menu items & quick actions exact order and Vietnamese labels
        List<String> quick = OverflowMenu.quickActionLabels();
        assert quick.size() == 5
                && "Tiến tới".equals(quick.get(0))
                && "Đánh dấu trang".equals(quick.get(1))
                && "Tệp đã tải xuống".equals(quick.get(2))
                && "Thông tin trang".equals(quick.get(3))
                && "Tải lại".equals(quick.get(4));

        List<String> rows = OverflowMenu.menuRowLabels();
        assert rows.contains("Tab mới")
                && rows.contains("Tab ẩn danh mới")
                && rows.contains("Lịch sử")
                && rows.contains("Tệp đã tải xuống")
                && rows.contains("Dấu trang")
                && rows.contains("Tìm trong trang")
                && rows.contains("Trang web cho máy tính")
                && rows.contains("Chặn quảng cáo")
                && rows.contains("DNS bảo mật")
                && rows.contains("Cài đặt");

        // Verify theme palette avoids legacy beige/serif AI tokens
        assert VeloTheme.LIGHT_BG == 0xFFFFFFFF : "Light toolbar/page must be pure #FFFFFF";
        assert VeloTheme.LIGHT_OMNIBOX == 0xFFF1F3F4 : "Light omnibox pill must be #F1F3F4";
        assert VeloTheme.DARK_BG == 0xFF1F1F1F : "Dark bg must be #1F1F1F";
        assert VeloTheme.INCOGNITO_BG == 0xFF202124 : "Incognito bg must be #202124";
        System.out.println("UI_CONTRACT_TEST_PASSED");
    }
}
