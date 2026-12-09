package com.velo.browser;

import java.util.List;

public class ChromeUiContractTest {
    public static void main(String[] args) {
        // Verify Chrome Overflow Menu items & quick actions exact order and Vietnamese labels
        List<String> quick = ChromeOverflowMenu.quickActionLabels();
        assert quick.size() == 5
                && "Tiến tới".equals(quick.get(0))
                && "Đánh dấu trang".equals(quick.get(1))
                && "Tệp đã tải xuống".equals(quick.get(2))
                && "Thông tin trang".equals(quick.get(3))
                && "Tải lại".equals(quick.get(4));

        List<String> rows = ChromeOverflowMenu.menuRowLabels();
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

        // Verify Chrome theme palette avoids legacy beige/serif AI tokens
        assert ChromeTheme.LIGHT_BG == 0xFFFFFFFF : "Chrome light toolbar/page must be pure #FFFFFF";
        assert ChromeTheme.LIGHT_OMNIBOX == 0xFFF1F3F4 : "Chrome light omnibox pill must be #F1F3F4";
        assert ChromeTheme.DARK_BG == 0xFF1F1F1F : "Chrome dark bg must be #1F1F1F";
        assert ChromeTheme.INCOGNITO_BG == 0xFF202124 : "Chrome incognito bg must be #202124";
        System.out.println("CHROME_UI_CONTRACT_TEST_PASSED");
    }
}
