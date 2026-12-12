
package ui;

import java.awt.Color;
import java.awt.Font;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class Palette {

    private static final class Theme {
        final Color bg;
        final Color bgSecondary;
        final Color primary;
        final Color secondary;

        Theme(String bg, String bgSecondary, String primary, String secondary) {
            this.bg = Color.decode(bg);
            this.bgSecondary = Color.decode(bgSecondary);
            this.primary = Color.decode(primary);
            this.secondary = Color.decode(secondary);
        }
    }

    private static final Map<String, Theme> THEMES = new LinkedHashMap<>();

    static {
        THEMES.put("AMBER", new Theme(
            "#0B0D0A", "#121611", "#FFB000", "#8C6000"
        ));

        THEMES.put("GREEN", new Theme(
            "#080D09", "#101A12", "#55FF77", "#287A3C"
        ));

        THEMES.put("ICE", new Theme(
            "#080C12", "#111A25", "#65C8FF", "#326B91"
        ));

        THEMES.put("RED", new Theme(
            "#100908", "#20110F", "#FF554D", "#96352F"
        ));

        THEMES.put("VIOLET", new Theme(
            "#0D0912", "#191020", "#C58AFF", "#704A91"
        ));
    }

    private static String currentTheme = "AMBER";

    public static Color BG_COLOR;
    public static Color BG_SECONDARY_COLOR;
    public static Color PRIMARY_COLOR;
    public static Color SECONDARY_COLOR;

    // Compatibilidad con los nombres utilizados en las vistas anteriores.
    public static Color AMBER_PRIMARY;
    public static Color AMBER_DIM;

    public static final Font FONT_TITLE =
        new Font(Font.MONOSPACED, Font.BOLD, 12);

    public static final Font FONT_BODY =
        new Font(Font.MONOSPACED, Font.PLAIN, 12);

    static {
        applyTheme(THEMES.get(currentTheme));
    }

    private Palette() {}

    private static void applyTheme(Theme theme) {
        BG_COLOR = theme.bg;
        BG_SECONDARY_COLOR = theme.bgSecondary;
        PRIMARY_COLOR = theme.primary;
        SECONDARY_COLOR = theme.secondary;

        AMBER_PRIMARY = PRIMARY_COLOR;
        AMBER_DIM = SECONDARY_COLOR;
    }

    /**
     * Cambia el tema activo.
     * Acepta el nombre sin distinguir mayúsculas/minúsculas.
     *
     * @return true si el tema existe y se ha aplicado.
     */
    public static synchronized boolean setTheme(String name) {
        if (name == null) return false;

        String key = name.trim().toUpperCase();
        Theme theme = THEMES.get(key);

        if (theme == null) return false;

        applyTheme(theme);
        currentTheme = key;
        return true;
    }

    public static String getThemeName() {
        return currentTheme;
    }

    public static Set<String> getThemeNames() {
        return Collections.unmodifiableSet(THEMES.keySet());
    }
}
