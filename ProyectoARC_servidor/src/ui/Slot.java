package ui;

import java.awt.*;
import javax.swing.*;


class Slot extends JPanel {
    private ModulePanel currentView;

    Slot() {
        super(new BorderLayout());
        setBackground(Palette.BG_SECONDARY_COLOR);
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