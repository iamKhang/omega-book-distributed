package gui.menu;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.UIScale;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.EmployeeDto;

import raven.toast.Notifications;

/**
 *
 * @author thanhcanhit
 */
public class Menu extends JPanel {

    /**
	 * 
	 */
	private static final long serialVersionUID = -7541352029039386022L;

	public static final int STORE_EMPLOYEE = 0;
	public static final int STORE_MANAGER = 1;

    public static JLabel lbl_currentEmployee;
    private static final String menuItems[][] = {
        {"Bán hàng"},
        {"Đơn hàng", "Quản lí đơn bán"},
        {"Nhập hàng", "Đơn đặt hàng", "Phiếu nhập kho", "Trả hàng nhà cung cấp", "Công nợ nhà cung cấp"},
        {"Kho", "Tồn kho", "Thẻ kho", "Chuyển kho", "Kiểm kê", "Xuất huỷ"},
        {"Đổi trả", "Tạo đơn đổi trả", "Quản lí đơn đổi trả", "Hoàn tiền"},
        {"Khuyến mãi", "Khuyến mãi trên hóa đơn", "Khuyến mãi trên loại sản phẩm"},
        {"Sản phẩm"},
        {"Nhân viên"},
        {"Khách hàng"},
        {"Thống kê", "Thống kê doanh thu", "Thống kê sản phẩm", "Thống kê khách hàng"},
        {"Báo cáo", "Kiểm tiền", "Kết toán", "Danh sách phiếu kiểm tiền", "Danh sách phiếu kết toán"},
        {"Khác", "Quản lí phiên đăng nhập", "Quản lí nhà cung cấp", "Quản lí thương hiệu"},
        {"Đăng xuất"}
    };

    /** Biểu tượng của từng nhóm menu trong {@code resources/imgs/menu/} (giữ tên file cũ khi chèn nhóm mới). */
    private static final String menuIcons[] = {
        "0", "1", "purchasing", "inventory", "2", "3", "4", "5", "6", "7", "8", "9", "10"
    };

    static String iconName(int menuIndex) {
        return menuIndex >= 0 && menuIndex < menuIcons.length ? menuIcons[menuIndex] : Integer.toString(menuIndex);
    }

//    row col
    private static final int employeeItemsBan[][] = {
        // Nhân viên bán hàng nhận hàng (phiếu nhập, chuyển kho), đếm kiểm kê, xem tồn; không đặt hàng, trả hàng
        // nhà cung cấp, xem công nợ (giai đoạn 4)
        {2, 3}, {2, 4}, {3, 5},
        // Nhân viên bán hàng được xác nhận/từ chối đơn đổi trả (giai đoạn 3)
        {4, 3},
        {5, 0}, {5, 1}, {5, 2},
        {7, 0},
        {11, 1}, {11, 2}
    };

    /** Hoàn tiền (chuyển khoản cho khách) chỉ dành cho kế toán. */
    private static final int managerItemsBan[][] = {
        {4, 3}
    };

    /** Kế toán xem đơn bán, chứng từ nhập hàng và kho; hoàn tiền cho khách và trả nợ nhà cung cấp. */
    private static final int accountantItemsAllowed[][] = {
        {1, 0}, {1, 1},
        {2, 0}, {2, 1}, {2, 2}, {2, 3}, {2, 4},
        {3, 0}, {3, 1}, {3, 2}, {3, 5},
        {4, 0}, {4, 2}, {4, 3},
        {12, 0}
    };

    public boolean isMenuFull() {
        return menuFull;
    }

    public void setMenuFull(boolean menuFull) {
        this.menuFull = menuFull;
        if (menuFull) {
            lbl_header.setText(headerName);
            lbl_header.setHorizontalAlignment(getComponentOrientation().isLeftToRight() ? JLabel.LEFT : JLabel.RIGHT);
        } else {
            lbl_header.setText("");
            lbl_header.setHorizontalAlignment(JLabel.CENTER);
        }
        for (Component com : pnl_menu.getComponents()) {
            if (com instanceof MenuItem) {
                ((MenuItem) com).setFull(menuFull);
            }
        }
        lightDarkMode.setMenuFull(menuFull);
        toolBarAccentColor.setMenuFull(menuFull);
    }

    public static boolean isBan(String menuItemName) {
//        Nếu chưa đăng nhập thì cấm tất cả
        if (!ClientContext.isLoggedIn()) {
            return true;
        }

//        Kế toán: chỉ các mục được liệt kê (vai trò do server xác thực, menu chỉ để dễ dùng)
        if (ClientContext.isAccountant()) {
            for (int[] item : accountantItemsAllowed) {
                if (menuItems[item[0]][item[1]].equals(menuItemName)) {
                    return false;
                }
            }
            return true;
        }

//        Xác định xem tài khoản thuộc loại nào để ban
        int roleIndex = ClientContext.isStoreManager() ? Menu.STORE_MANAGER : Menu.STORE_EMPLOYEE;

        for (String banItem : getBanList(roleIndex)) {
            if (banItem.equals(menuItemName)) {
                return true;
            }
        }
        return false;
    }

    public static ArrayList<String> getBanList(int role) {
        ArrayList<String> banList = new ArrayList<>();
        int[][] itemsBan;
        switch (role) {
            case STORE_EMPLOYEE:
                itemsBan = employeeItemsBan;
                break;
            case STORE_MANAGER:
                itemsBan = managerItemsBan;
                break;
            default:
                itemsBan = employeeItemsBan;
        }

        for (int[] item : itemsBan) {
            int row = item[0];
            int col = item[1];
            banList.add(menuItems[row][col]);
        }

        return banList;
    }

    private final List<MenuEvent> events = new ArrayList<>();
    private boolean menuFull = true;
    private final String headerName = "Omega Book";

    protected final boolean hideMenuTitleOnMinimum = true;
    protected final int menuTitleLeftInset = 5;
    protected final int menuTitleVgap = 5;
    protected final int menuMaxWidth = 250;
    protected final int menuMinWidth = 60;
    protected final int headerFullHgap = 5;

    public Menu() {
        init();
    }

    public void rerender() {
        this.removeAll();
        init();
    }

    private void init() {
        setLayout(new MenuLayout());
        putClientProperty(FlatClientProperties.STYLE, ""
                + "border:20,2,2,2;"
                + "background:$Menu.background;"
                + "arc:10");
        lbl_header = new JLabel(headerName);
        lbl_header.setIcon(new FlatSVGIcon(new File("resources/imgs/icon.svg")));
        lbl_header.setIconTextGap(20);
        lbl_header.putClientProperty(FlatClientProperties.STYLE, ""
                + "border: 5,5,5,5;"
                + "font:$Menu.header.font;"
                + "foreground:$Menu.foreground");

        //  Menu
        scr_main = new JScrollPane();
        pnl_menu = new JPanel(new MenuItemLayout(this));
        pnl_menu.putClientProperty(FlatClientProperties.STYLE, ""
                + "border:5,5,5,5;"
                + "background:$Menu.background");

        scr_main.setViewportView(pnl_menu);
        scr_main.putClientProperty(FlatClientProperties.STYLE, ""
                + "border:null");
        JScrollBar vscroll = scr_main.getVerticalScrollBar();
        vscroll.setUnitIncrement(10);
        vscroll.putClientProperty(FlatClientProperties.STYLE, ""
                + "width:$Menu.scroll.width;"
                + "trackInsets:$Menu.scroll.trackInsets;"
                + "thumbInsets:$Menu.scroll.thumbInsets;"
                + "background:$Menu.ScrollBar.background;"
                + "thumb:$Menu.ScrollBar.thumb");
        createMenu();
        lightDarkMode = new LightDarkMode();
        toolBarAccentColor = new ToolBarAccentColor(this);
        toolBarAccentColor.setVisible(FlatUIUtils.getUIBoolean("AccentControl.show", false));
        add(lbl_header);
        add(scr_main);
        add(lightDarkMode);
        add(toolBarAccentColor);
    }

    private void createMenu() {
        EmployeeDto employee = ClientContext.employee();
        String title = employee == null ? " Omega Book " : String.format(" %s. %s ", employee.role().displayName(), employee.name());
        lbl_currentEmployee = createTitle(title);
        pnl_menu.add(lbl_currentEmployee);

//        Render danh sách menu phía bên trên
        int index = 0;
        for (String[] menuItemName : menuItems) {
            String menuName = menuItemName[0];
            if (menuName.startsWith("~") && menuName.endsWith("~")) {
                pnl_menu.add(createTitle(menuName));
            } else {
                MenuItem menuItem = new MenuItem(this, menuItemName, index++, events);
                pnl_menu.add(menuItem);
            }
        }
    }

    private JLabel createTitle(String title) {
        String menuName = title.substring(1, title.length() - 1);
        JLabel lbTitle = new JLabel(menuName);
        lbTitle.putClientProperty(FlatClientProperties.STYLE, ""
                + "font:$Menu.label.font;"
                + "foreground:$Menu.title.foreground");
        return lbTitle;
    }

    public void setSelectedMenu(int index, int subIndex) {
        runEvent(index, subIndex);
    }

    protected void setSelected(int index, int subIndex) {
        int size = pnl_menu.getComponentCount();
        for (int i = 0; i < size; i++) {
            Component com = pnl_menu.getComponent(i);
            if (com instanceof MenuItem) {
                MenuItem item = (MenuItem) com;
                if (item.getMenuIndex() == index) {
                    item.setSelectedIndex(subIndex);
                } else {
                    item.setSelectedIndex(-1);
                }
            }
        }
    }

    protected void runEvent(int index, int subIndex) {
//        Chặn tập trung: mọi đường vào chức năng (menu đầy đủ, menu thu gọn, gọi trực tiếp) đều qua đây
        if (isBan(menuItems[index][subIndex])) {
            Notifications.getInstance().show(Notifications.Type.INFO, "Tài khoản của bạn không thể sử dụng chức năng này");
            return;
        }
        MenuAction menuAction = new MenuAction();
        for (MenuEvent event : events) {
            event.menuSelected(index, subIndex, menuAction);
        }
        if (!menuAction.isCancel()) {
            setSelected(index, subIndex);
        }
    }

    public void addMenuEvent(MenuEvent event) {
        events.add(event);
    }

    public void hideMenuItem() {
        for (Component com : pnl_menu.getComponents()) {
            if (com instanceof MenuItem) {
                ((MenuItem) com).hideMenuItem();
            }
        }
        revalidate();
    }

    public boolean isHideMenuTitleOnMinimum() {
        return hideMenuTitleOnMinimum;
    }

    public int getMenuTitleLeftInset() {
        return menuTitleLeftInset;
    }

    public int getMenuTitleVgap() {
        return menuTitleVgap;
    }

    public int getMenuMaxWidth() {
        return menuMaxWidth;
    }

    public int getMenuMinWidth() {
        return menuMinWidth;
    }

    private JLabel lbl_header;
    private JScrollPane scr_main;
    private JPanel pnl_menu;
    private LightDarkMode lightDarkMode;
    private ToolBarAccentColor toolBarAccentColor;

    private class MenuLayout implements LayoutManager {

        @Override
        public void addLayoutComponent(String name, Component comp) {
        }

        @Override
        public void removeLayoutComponent(Component comp) {
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            synchronized (parent.getTreeLock()) {
                return new Dimension(5, 5);
            }
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            synchronized (parent.getTreeLock()) {
                return new Dimension(0, 0);
            }
        }

        @Override
        public void layoutContainer(Container parent) {
            synchronized (parent.getTreeLock()) {
                Insets insets = parent.getInsets();
                int x = insets.left;
                int y = insets.top;
                int gap = UIScale.scale(5);
                int sheaderFullHgap = UIScale.scale(headerFullHgap);
                int width = parent.getWidth() - (insets.left + insets.right);
                int height = parent.getHeight() - (insets.top + insets.bottom);
                int iconWidth = width;
                int iconHeight = lbl_header.getPreferredSize().height;
                int hgap = menuFull ? sheaderFullHgap : 0;
                int accentColorHeight = 0;
                if (toolBarAccentColor.isVisible()) {
                    accentColorHeight = toolBarAccentColor.getPreferredSize().height + gap;
                }

                lbl_header.setBounds(x + hgap, y, iconWidth - (hgap * 2), iconHeight);
                int ldgap = UIScale.scale(10);
                int ldWidth = width - ldgap * 2;
                int ldHeight = lightDarkMode.getPreferredSize().height;
                int ldx = x + ldgap;
                int ldy = y + height - ldHeight - ldgap - accentColorHeight;

                int menux = x;
                int menuy = y + iconHeight + gap;
                int menuWidth = width;
                int menuHeight = height - (iconHeight + gap) - (ldHeight + ldgap * 2) - (accentColorHeight);
                scr_main.setBounds(menux, menuy, menuWidth, menuHeight);

                lightDarkMode.setBounds(ldx, ldy, ldWidth, ldHeight);

                if (toolBarAccentColor.isVisible()) {
                    int tbheight = toolBarAccentColor.getPreferredSize().height;
                    int tbwidth = Math.min(toolBarAccentColor.getPreferredSize().width, ldWidth);
                    int tby = y + height - tbheight - ldgap;
                    int tbx = ldx + ((ldWidth - tbwidth) / 2);
                    toolBarAccentColor.setBounds(tbx, tby, tbwidth, tbheight);
                }
            }
        }
    }
}
