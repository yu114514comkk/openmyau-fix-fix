package myau.ui.components;

import myau.Myau;
import myau.config.Config;
import myau.module.modules.HUD;
import myau.ui.ClickGui;
import myau.ui.Component;
import net.minecraft.client.gui.FontRenderer;

import java.awt.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One config entry in the ClickGUI Config category.
 * Left click loads, right click toggles a sub menu with Save / Delete.
 */
public class ConfigComponent implements Component {
    private final ConfigCategoryComponent category;
    private final String configName;
    private int offsetY;
    private boolean hovered;
    private boolean submenuOpen;

    public ConfigComponent(ConfigCategoryComponent category, String configName, int offsetY) {
        this.category = category;
        this.configName = configName;
        this.offsetY = offsetY;
    }

    public String getConfigName() {
        return this.configName;
    }

    public boolean isSubmenuOpen() {
        return this.submenuOpen;
    }

    public void closeSubmenu() {
        this.submenuOpen = false;
    }

    // placeholder entry shown when the config folder is empty
    private boolean isPlaceholder() {
        return this.configName.startsWith("(");
    }

    public boolean isSelected() {
        return this.configName.equals(Config.lastConfig);
    }

    @Override
    public void draw(AtomicInteger offset) {
        FontRenderer fr = ClickGui.getInstance().getCurrentRenderer();
        int textColor;
        if (this.isPlaceholder()) {
            textColor = new Color(100, 100, 100).getRGB();
        } else if (this.isSelected()) {
            textColor = ((HUD) Myau.moduleManager.modules.get(HUD.class)).getColor(System.currentTimeMillis(), offset.get()).getRGB();
        } else if (this.hovered) {
            textColor = new Color(220, 220, 220).getRGB();
        } else {
            textColor = new Color(160, 160, 160).getRGB();
        }

        String label = this.configName;
        int maxWidth = this.category.getWidth() - 8;
        if (fr.getStringWidth(label) > maxWidth) {
            label = fr.trimStringToWidth(label, maxWidth - 8) + "...";
        }

        float x = (float) (this.category.getX() + this.category.getWidth() / 2 - fr.getStringWidth(label) / 2);
        float y = (float) (this.category.getY() + this.offsetY + 4);
        fr.drawStringWithShadow(label, x, y, textColor);
    }

    /** Called by ClickGui after all categories render, outside the scissor clip. */
    public void drawSubmenu() {
        if (!this.submenuOpen || this.isPlaceholder()) return;
        FontRenderer fr = ClickGui.getInstance().getCurrentRenderer();
        int sx = this.category.getX() + this.category.getWidth() + 2;
        int sy = this.category.getY() + this.offsetY;
        net.minecraft.client.gui.Gui.drawRect(sx, sy, sx + 44, sy + 32, new Color(0, 0, 0, 190).getRGB());
        fr.drawStringWithShadow("Save", sx + 4, sy + 4, new Color(120, 255, 120).getRGB());
        fr.drawStringWithShadow("Delete", sx + 4, sy + 18, new Color(255, 110, 110).getRGB());
    }

    @Override
    public void update(int mousePosX, int mousePosY) {
        this.hovered = this.isHovered(mousePosX, mousePosY);
    }

    private int submenuX() {
        return this.category.getX() + this.category.getWidth() + 2;
    }

    private int submenuY() {
        return this.category.getY() + this.offsetY;
    }

    private boolean inSaveRow(int x, int y) {
        return x >= this.submenuX() && x <= this.submenuX() + 44
                && y >= this.submenuY() && y < this.submenuY() + 16;
    }

    private boolean inDeleteRow(int x, int y) {
        return x >= this.submenuX() && x <= this.submenuX() + 44
                && y >= this.submenuY() + 16 && y < this.submenuY() + 32;
    }

    @Override
    public void mouseDown(int x, int y, int button) {
        if (this.isPlaceholder()) return;

        if (this.submenuOpen) {
            if (button == 0 && this.inSaveRow(x, y)) {
                new Config(this.configName, true).save();
                this.submenuOpen = false;
                return;
            }
            if (button == 0 && this.inDeleteRow(x, y)) {
                File file = new File("./config/Myau/", this.configName + ".json");
                if (file.exists()) file.delete();
                this.submenuOpen = false;
                this.category.refreshList();
                return;
            }
            if (this.inSaveRow(x, y) || this.inDeleteRow(x, y)) return;
        }

        if (!this.isHovered(x, y)) return;
        if (button == 0) {
            new Config(this.configName, false).load();
            this.submenuOpen = false;
        } else if (button == 1) {
            this.category.closeAllSubmenus();
            this.submenuOpen = !this.submenuOpen;
        }
    }

    @Override
    public void mouseReleased(int x, int y, int button) {
    }

    @Override
    public void keyTyped(char chatTyped, int keyCode) {
    }

    @Override
    public void setComponentStartAt(int newOffsetY) {
        this.offsetY = newOffsetY;
    }

    public boolean isHovered(int x, int y) {
        return x > this.category.getX() && x < this.category.getX() + this.category.getWidth()
                && y > this.category.getY() + this.offsetY && y < this.category.getY() + this.offsetY + 16;
    }

    @Override
    public int getHeight() {
        return 16;
    }

    @Override
    public boolean isVisible() {
        return true;
    }
}
