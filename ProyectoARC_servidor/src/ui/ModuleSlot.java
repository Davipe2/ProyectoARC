package ui;

import java.awt.*;
import javax.swing.*;


class ModuleSlot extends JPanel {
    private ModulePanel currentView;

    ModuleSlot() {
        super(new BorderLayout());
        setBackground(Palette.BG_ELEVATED);
        setOpaque(true);
    }

    public void setView(ModulePanel nextView) {
        if (currentView != null) {
            remove(currentView);
        }
        currentView = nextView;
        if (currentView != null) {
            add(currentView, BorderLayout.CENTER);
        }
        revalidate();
        repaint();
    }

    public ModulePanel getView() {
        return currentView;
    }
    
}