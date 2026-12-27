package myau.ui.components;

import myau.module.Module;
import myau.ui.Component;
import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ClickGUI 的「Config」分类：列出 ./config/Myau/ 下的所有 .json 配置文件。
 * 每个条目是一个 ConfigComponent（左键加载 / 右键保存）。
 */
public class ConfigCategoryComponent extends CategoryComponent {
    private static final File CONFIG_DIR = new File("./config/Myau/");

    public ConfigCategoryComponent(String categoryName) {
        // 传空模块列表；后面用 ConfigComponent 填满 modulesInCategory
        super(categoryName, new ArrayList<Module>());
        refreshList();
    }

    /** 重新扫描 config 目录，重建条目列表。 */
    public void refreshList() {
        List<String> names = new ArrayList<>();
        File[] files = CONFIG_DIR.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.isFile()) continue;
                String n = file.getName();
                if (!n.toLowerCase().endsWith(".json")) continue;
                names.add(FilenameUtils.removeExtension(n));
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);

        this.modulesInCategory.clear();
        int tY = 16; // bh(13)+3 与 CategoryComponent 一致
        if (names.isEmpty()) {
            // 目录为空时放一个不可点的占位条目，避免空列表造成的 UI 麻烦
            this.modulesInCategory.add(new ConfigComponent(this, "(no configs)", tY));
            tY += 16;
        } else {
            for (String name : names) {
                ConfigComponent c = new ConfigComponent(this, name, tY);
                this.modulesInCategory.add(c);
                tY += c.getHeight();
            }
        }
        updateAllOffsets();
    }

    @Override
    public void setOpened(boolean on) {
        boolean wasOpened = isOpened();
        super.setOpened(on);
        // rescan the folder on each expand so new files show up
        if (!wasOpened && on) {
            refreshList();
        }
    }

    /** Close every entry's side submenu (only one may be open at a time). */
    public void closeAllSubmenus() {
        for (Component c : this.modulesInCategory) {
            if (c instanceof ConfigComponent) {
                ((ConfigComponent) c).closeSubmenu();
            }
        }
    }
}
