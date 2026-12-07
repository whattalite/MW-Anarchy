package com.automoder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class AutoModerScreen extends Screen {

    private static final int COL_BACKDROP     = 0x8006070A;
    private static final int COL_WINDOW_BG    = 0xF5111318;
    private static final int COL_SIDEBAR_BG   = 0xFA0C0E13;
    private static final int COL_CARD_BG      = 0xFF171A22;
    private static final int COL_CARD_HOVER   = 0xFF1F232E;
    private static final int COL_BORDER       = 0xFF252A36;
    private static final int COL_ACCENT       = 0xFF5B8DEF;
    private static final int COL_ACCENT_SOFT  = 0x265B8DEF;
    private static final int COL_TEXT_PRIMARY = 0xFFF3F4F6;
    private static final int COL_TEXT_MUTED   = 0xFF8A91A4;
    private static final int COL_SUCCESS      = 0xFF22C55E;
    private static final int COL_SUCCESS_SOFT = 0x2422C55E;
    private static final int COL_DANGER       = 0xFFEF4444;
    private static final int COL_DANGER_SOFT  = 0x24EF4444;
    private static final int COL_WARNING      = 0xFFF59E0B;

    private enum Tab {
        OVERVIEW("Главная"),
        RULE_51("5.1"),
        MULTIPLE("Многократ"),
        SETTINGS("Настройки");

        final String title;
        Tab(String title) { this.title = title; }
    }

    private record Ban51Option(String label, String cmdTemplate, boolean isSevere) {}
    private record MultiOption(String label, String durationCode) {}

    private record VisualButton(
            int x, int y, int w, int h,
            String label,
            int bg, int hoverBg,
            int border, int hoverBorder,
            int textColor,
            Tab tabIcon,
            boolean activeTab
    ) {}

    private static final List<Ban51Option> OPTIONS_51 = List.of(
            new Ban51Option("Чит", "ban %s 5.1 server:anarchy -s", true),
            new Ban51Option("Отказ", "ban %s 5.1[Отказ от проверки] server:anarchy -s", true),
            new Ban51Option("Игнор", "ban %s 5.1[Игнор пройти проверку] server:anarchy -s", true),
            new Ban51Option("Лив", "ban %s 5.1[Лив с проверки] server:anarchy -s", true),
            new Ban51Option("Хранение", "ban %s 5.1[Хранение] server:anarchy -s", true),
            new Ban51Option("Признание (30д)", "ban %s 30d 5.1[Признание] server:anarchy -s", false),
            new Ban51Option("Тим (14д)", "ban %s 14d 5.1[Тим с читером] server:anarchy -s", false)
    );

    private static final List<MultiOption> OPTIONS_MULTI = List.of(
            new MultiOption("3 дня", "3d"),
            new MultiOption("7 дней", "7d"),
            new MultiOption("14 дней", "14d"),
            new MultiOption("30 дней", "30d"),
            new MultiOption("60 дней", "60d"),
            new MultiOption("Навсегда", "perm")
    );

    private final List<VisualButton> visualButtons = new ArrayList<>();
    private Tab currentTab = Tab.OVERVIEW;

    private String targetNick51 = AutoModerClient.activeCheatCheck != null ? AutoModerClient.activeCheatCheck.targetNick : "";
    private String targetNickMulti = "";
    private String nickDraft = AutoModerClient.config.myNick != null ? AutoModerClient.config.myNick : "";
    private String modNickDraft = AutoModerClient.getModeratorNick();

    private EditBox targetField;
    private EditBox nickField;
    private EditBox modNickField;

    private int winX, winY, winW, winH;
    private final int sidebarW = 132;

    public AutoModerScreen() {
        super(Component.literal("AutoModer"));
    }

    @Override
    protected void init() {
        winW = Math.min(520, this.width - 32);
        winH = Math.min(310, this.height - 24);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;

        rebuildScreenWidgets();
    }

    private void addFlatButton(int x, int y, int w, int h, String label, boolean isClose, Button.OnPress onPress) {
        addFlatButton(
                x, y, w, h, label,
                isClose ? COL_DANGER_SOFT : COL_CARD_BG,
                isClose ? 0x44EF4444 : COL_CARD_HOVER,
                COL_BORDER,
                isClose ? COL_DANGER : COL_ACCENT,
                isClose ? COL_DANGER : COL_TEXT_PRIMARY,
                onPress
        );
    }

    private void addFlatButton(int x, int y, int w, int h, String label, int bg, int textColor, Button.OnPress onPress) {
        addFlatButton(x, y, w, h, label, bg, COL_CARD_HOVER, COL_BORDER, COL_ACCENT, textColor, onPress);
    }

    private void addFlatButton(int x, int y, int w, int h, String label, int bg, int hoverBg, int border, int hoverBorder, int textColor, Button.OnPress onPress) {
        Button widget = Button.builder(Component.literal(label), onPress)
                .bounds(x, y, w, h)
                .build();
        this.addWidget(widget);
        visualButtons.add(new VisualButton(x, y, w, h, label, bg, hoverBg, border, hoverBorder, textColor, null, false));
    }

    private void addTabButton(int x, int y, int w, int h, Tab tab, boolean active, Button.OnPress onPress) {
        Button widget = Button.builder(Component.literal(tab.title), onPress)
                .bounds(x, y, w, h)
                .build();
        this.addWidget(widget);
        visualButtons.add(new VisualButton(
                x, y, w, h, tab.title,
                active ? COL_CARD_HOVER : 0x00000000,
                active ? COL_CARD_HOVER : 0x18FFFFFF,
                0x00000000, 0x00000000,
                active ? COL_TEXT_PRIMARY : COL_TEXT_MUTED,
                tab, active
        ));
    }

    private void rebuildScreenWidgets() {
        this.clearWidgets();
        visualButtons.clear();

        int cx = winX + sidebarW + 16;
        int cw = winW - sidebarW - 32;

        addFlatButton(winX + winW - 28, winY + 10, 18, 18, "✕", true, btn -> this.onClose());

        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            int by = winY + 52 + i * 28;
            addTabButton(winX + 8, by, sidebarW - 16, 24, tab, currentTab == tab, btn -> {
                currentTab = tab;
                rebuildScreenWidgets();
            });
        }

        switch (currentTab) {
            case OVERVIEW -> initOverview(cx, cw);
            case RULE_51 -> initRule51(cx, cw);
            case MULTIPLE -> initMultiple(cx, cw);
            case SETTINGS -> initSettings(cx, cw);
        }
    }

    private void initOverview(int cx, int cw) {
        boolean auth = DatabaseManager.isAuthorized();
        boolean on = auth && AutoModerClient.config.enabled;

        String statusLabel = !auth ? "ЗАБЛОКИРОВАН" : (on ? "● ВКЛЮЧЕН" : "○ НА ПАУЗЕ");
        int statusBg = on ? COL_SUCCESS_SOFT : COL_DANGER_SOFT;
        int statusCol = on ? COL_SUCCESS : COL_DANGER;

        addFlatButton(
                cx + cw - 102, winY + 54, 92, 22,
                statusLabel, statusBg, statusCol,
                btn -> {
                    if (!DatabaseManager.isAuthorized()) {
                        currentTab = Tab.SETTINGS;
                        rebuildScreenWidgets();
                        return;
                    }
                    AutoModerClient.config.enabled = !AutoModerClient.config.enabled;
                    AutoModerClient.saveConfig();
                    rebuildScreenWidgets();
                }
        );

        int halfW = (cw - 10) / 2;
        int bottomY = winY + winH - 36;
        addFlatButton(cx, bottomY, halfW, 24, "Панель 5.1", false, btn -> {
            currentTab = Tab.RULE_51;
            rebuildScreenWidgets();
        });
        addFlatButton(cx + halfW + 10, bottomY, halfW, 24, "Многократ", false, btn -> {
            currentTab = Tab.MULTIPLE;
            rebuildScreenWidgets();
        });
    }

    private void initRule51(int cx, int cw) {
        boolean hasActiveCheck = AutoModerClient.activeCheatCheck != null;
        int rightBtnsW = hasActiveCheck ? 146 : 70;

        targetField = new EditBox(this.font, cx, winY + 58, cw - rightBtnsW - 6, 20, Component.literal("Ник"));
        targetField.setHint(Component.literal("Введите ник нарушителя..."));
        targetField.setValue(targetNick51);
        targetField.setResponder(s -> targetNick51 = s.trim());
        this.addRenderableWidget(targetField);

        addFlatButton(cx + cw - rightBtnsW, winY + 58, 70, 20, "Очистить", false, btn -> {
            targetNick51 = "";
            rebuildScreenWidgets();
        });

        if (hasActiveCheck) {
            addFlatButton(cx + cw - 72, winY + 58, 72, 20, "Отпустить", COL_SUCCESS_SOFT, COL_SUCCESS, btn -> {
                AutoModerClient.releaseCheatCheck();
                rebuildScreenWidgets();
            });
        }

        int colW = (cw - 8) / 2;
        int startY = winY + 88;
        for (int i = 0; i < OPTIONS_51.size(); i++) {
            Ban51Option opt = OPTIONS_51.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = cx + col * (colW + 8);
            int by = startY + row * 30;
            int w = (i == OPTIONS_51.size() - 1 && OPTIONS_51.size() % 2 == 1) ? cw : colW;

            addFlatButton(
                    bx, by, w, 24,
                    opt.label(),
                    opt.isSevere() ? COL_DANGER_SOFT : COL_ACCENT_SOFT,
                    opt.isSevere() ? 0xFFFCA5A5 : COL_ACCENT,
                    btn -> {
                        if (!DatabaseManager.isAuthorized()) {
                            AutoModerClient.info("§cМод не активирован в БД.");
                            return;
                        }
                        if (targetNick51.isEmpty()) {
                            AutoModerClient.info("§cСначала введите ник игрока!");
                            return;
                        }
                        String cmd = String.format(opt.cmdTemplate(), targetNick51);
                        if (AutoModerClient.activeCheatCheck != null
                                && AutoModerClient.activeCheatCheck.targetNick.equalsIgnoreCase(targetNick51)) {
                            AutoModerClient.activeCheatCheck = null;
                        }
                        if (minecraft != null && minecraft.getConnection() != null) {
                            minecraft.getConnection().sendCommand(cmd);
                            this.onClose();
                        }
                    }
            );
        }
    }

    private void initMultiple(int cx, int cw) {
        targetField = new EditBox(this.font, cx, winY + 58, cw - 76, 20, Component.literal("Ник"));
        targetField.setHint(Component.literal("Введите ник нарушителя..."));
        targetField.setValue(targetNickMulti);
        targetField.setResponder(s -> targetNickMulti = s.trim());
        this.addRenderableWidget(targetField);

        addFlatButton(cx + cw - 70, winY + 58, 70, 20, "Очистить", false, btn -> {
            targetNickMulti = "";
            rebuildScreenWidgets();
        });

        int colW = (cw - 8) / 2;
        int startY = winY + 92;
        for (int i = 0; i < OPTIONS_MULTI.size(); i++) {
            MultiOption opt = OPTIONS_MULTI.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = cx + col * (colW + 8);
            int by = startY + row * 34;

            boolean isPerm = opt.durationCode().equals("perm");

            addFlatButton(
                    bx, by, colW, 26,
                    opt.label(),
                    isPerm ? COL_DANGER_SOFT : COL_CARD_BG,
                    isPerm ? COL_DANGER : COL_TEXT_PRIMARY,
                    btn -> {
                        if (!DatabaseManager.isAuthorized()) {
                            AutoModerClient.info("§cМод не активирован в БД.");
                            return;
                        }
                        if (targetNickMulti.isEmpty()) {
                            AutoModerClient.info("§cСначала введите ник игрока!");
                            return;
                        }
                        String cmd;
                        if (isPerm) {
                            cmd = "ban " + targetNickMulti + " Многократное нарушение правил проекта. [При повторном нарушении срок будет увеличен] (Навсегда) server:anarchy -s";
                        } else {
                            String d = opt.durationCode();
                            cmd = "ban " + targetNickMulti + " " + d + " Многократное нарушение правил проекта. [При повторном нарушении срок будет увеличен] (" + d + ") server:anarchy -s";
                        }
                        if (minecraft != null && minecraft.getConnection() != null) {
                            minecraft.getConnection().sendCommand(cmd);
                            this.onClose();
                        }
                    }
            );
        }
    }

    private void initSettings(int cx, int cw) {
        nickField = new EditBox(this.font, cx + 10, winY + 64, cw - 118, 20, Component.literal("Ник"));
        nickField.setHint(Component.literal("Введите ник хелпера..."));
        nickField.setValue(nickDraft);
        nickField.setResponder(s -> nickDraft = s);
        this.addRenderableWidget(nickField);

        addFlatButton(
                cx + cw - 102, winY + 64, 92, 20,
                "Привязать к ПК",
                COL_ACCENT_SOFT, COL_ACCENT,
                btn -> {
                    if (nickDraft.isBlank()) return;
                    DatabaseManager.registerNickAsync(nickDraft).thenAccept(st -> {
                        Minecraft.getInstance().execute(this::rebuildScreenWidgets);
                    });
                    rebuildScreenWidgets();
                }
        );

        boolean enabled = AutoModerClient.config.enabled;
        addFlatButton(
                cx + cw - 92, winY + 104, 82, 20,
                enabled ? "ВКЛЮЧЕН" : "ВЫКЛЮЧЕН",
                enabled ? COL_SUCCESS_SOFT : COL_DANGER_SOFT,
                enabled ? COL_SUCCESS : COL_DANGER,
                btn -> {
                    AutoModerClient.config.enabled = !AutoModerClient.config.enabled;
                    AutoModerClient.saveConfig();
                    rebuildScreenWidgets();
                }
        );

        modNickField = new EditBox(this.font, cx + 128, winY + 144, cw - 206, 20, Component.literal("Ник модератора"));
        modNickField.setHint(Component.literal("astr0hunter"));
        modNickField.setValue(modNickDraft);
        modNickField.setResponder(s -> modNickDraft = s);
        this.addRenderableWidget(modNickField);

        addFlatButton(
                cx + cw - 72, winY + 144, 62, 20,
                "Сохранить",
                COL_ACCENT_SOFT, COL_ACCENT,
                btn -> {
                    String trimmed = modNickDraft.trim();
                    AutoModerClient.config.moderatorNick = trimmed.isEmpty() ? "astr0hunter" : trimmed;
                    modNickDraft = AutoModerClient.config.moderatorNick;
                    AutoModerClient.saveConfig();
                    AutoModerClient.info("§aНик модератора для /ww сохранён: §e" + modNickDraft);
                    rebuildScreenWidgets();
                }
        );

        addFlatButton(
                cx + cw - 134, winY + 186, 124, 22,
                "Настроить клавиши...",
                COL_ACCENT_SOFT, COL_ACCENT,
                btn -> {
                    if (minecraft != null) {
                        AutoModerClient.openGuiScreen(minecraft, new KeyBindsScreen(this, minecraft.options));
                    }
                }
        );
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, COL_BACKDROP);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        this.extractBackground(context, mouseX, mouseY, delta);

        context.fill(winX, winY, winX + winW, winY + winH, COL_WINDOW_BG);
        drawBorder(context, winX, winY, winW, winH, COL_BORDER);

        context.fill(winX + 1, winY + 1, winX + sidebarW, winY + winH - 1, COL_SIDEBAR_BG);
        context.fill(winX + sidebarW, winY + 1, winX + sidebarW + 1, winY + winH - 1, COL_BORDER);

        drawShieldIcon(context, winX + 14, winY + 15, COL_ACCENT);
        context.text(this.font, "AutoModer", winX + 32, winY + 14, COL_TEXT_PRIMARY, false);
        context.text(this.font, "anarchy 26.3", winX + 32, winY + 25, COL_TEXT_MUTED, false);
        context.fill(winX + 10, winY + 42, winX + sidebarW - 10, winY + 43, COL_BORDER);

        context.fill(winX + 10, winY + winH - 38, winX + sidebarW - 10, winY + winH - 37, COL_BORDER);
        drawUserIcon(context, winX + 14, winY + winH - 27, DatabaseManager.isAuthorized() ? COL_SUCCESS : COL_DANGER);
        String savedNick = AutoModerClient.config.myNick;
        String nickText = (savedNick == null || savedNick.isEmpty()) ? "Не привязан" : savedNick;
        int nickCol = DatabaseManager.isAuthorized() ? COL_TEXT_PRIMARY : COL_DANGER;
        context.text(this.font, trimText(nickText, 14), winX + 30, winY + winH - 29, nickCol, false);
        context.text(this.font, DatabaseManager.isAuthorized() ? "Доступ: ОК" : "Заблокирован", winX + 30, winY + winH - 18, COL_TEXT_MUTED, false);

        int cx = winX + sidebarW + 16;
        int cw = winW - sidebarW - 32;
        context.text(this.font, currentTab.title, cx, winY + 15, COL_TEXT_PRIMARY, false);
        context.fill(cx, winY + 33, cx + cw, winY + 34, COL_BORDER);

        switch (currentTab) {
            case OVERVIEW -> renderOverview(context, cx, cw);
            case RULE_51 -> renderRule51(context, cx, cw);
            case MULTIPLE -> renderMultiple(context, cx, cw);
            case SETTINGS -> renderSettings(context, cx, cw);
        }

        renderCustomButtons(context, mouseX, mouseY);
        super.extractRenderState(context, mouseX, mouseY, delta);
    }

    private void renderCustomButtons(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        for (VisualButton b : visualButtons) {
            boolean hovered = mouseX >= b.x() && mouseX < b.x() + b.w() && mouseY >= b.y() && mouseY < b.y() + b.h();
            int bg = hovered ? b.hoverBg() : b.bg();
            if ((bg >>> 24) > 0) {
                context.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), bg);
            }

            if (b.tabIcon() != null) {
                if (b.activeTab()) {
                    context.fill(b.x(), b.y() + 4, b.x() + 2, b.y() + b.h() - 4, COL_ACCENT);
                }
                int iconColor = b.activeTab() ? COL_ACCENT : COL_TEXT_MUTED;
                int ix = b.x() + 8;
                int iy = b.y() + 7;
                switch (b.tabIcon()) {
                    case OVERVIEW -> drawHomeIcon(context, ix, iy, iconColor);
                    case RULE_51 -> drawShieldSmallIcon(context, ix, iy, iconColor);
                    case MULTIPLE -> drawRulesIcon(context, ix, iy, iconColor);
                    case SETTINGS -> drawSettingsIcon(context, ix, iy, iconColor);
                }
                context.text(this.font, b.label(), b.x() + 24, b.y() + 8, b.textColor(), false);
            } else {
                int border = hovered ? b.hoverBorder() : b.border();
                if ((border >>> 24) > 0) {
                    drawBorder(context, b.x(), b.y(), b.w(), b.h(), border);
                }
                int tw = this.font.width(b.label());
                int tx = b.x() + (b.w() - tw) / 2;
                int ty = b.y() + (b.h() - 8) / 2;
                context.text(this.font, b.label(), tx, ty, b.textColor(), false);
            }
        }
    }

    private void renderOverview(GuiGraphicsExtractor context, int cx, int cw) {
        drawCard(context, cx, winY + 44, cw, 42);
        context.text(this.font, "Статус базы данных", cx + 12, winY + 52, COL_TEXT_PRIMARY, false);
        int stateColor = DatabaseManager.isAuthorized() ? COL_SUCCESS : COL_DANGER;
        context.text(this.font, DatabaseManager.getState().label, cx + 12, winY + 65, stateColor, false);

        int gap = 8;
        int cardW = (cw - gap * 2) / 3;
        int statsY = winY + 94;

        drawCard(context, cx, statsY, cardW, 44);
        drawRulesIcon(context, cx + 10, statsY + 9, COL_ACCENT);
        context.text(this.font, "5.1 / 5.3", cx + 25, statsY + 9, COL_TEXT_PRIMARY, false);
        context.text(this.font, "Читы / Подсеть /24", cx + 10, statsY + 26, COL_TEXT_MUTED, false);

        int c2x = cx + cardW + gap;
        drawCard(context, c2x, statsY, cardW, 44);
        drawChatIcon(context, c2x + 10, statsY + 9, COL_SUCCESS);
        context.text(this.font, "6.1 / 6.3", c2x + 25, statsY + 9, COL_TEXT_PRIMARY, false);
        context.text(this.font, "Чат (+realname)", c2x + 10, statsY + 26, COL_TEXT_MUTED, false);

        int c3x = cx + (cardW + gap) * 2;
        drawCard(context, c3x, statsY, cardW, 44);
        drawKeyIcon(context, c3x + 10, statsY + 9, COL_WARNING);
        String keysLabel = trimText(AutoModerClient.getMenuKeyName() + " / " + AutoModerClient.getToggleKeyName(), 12);
        context.text(this.font, keysLabel, c3x + 25, statsY + 9, COL_TEXT_PRIMARY, false);
        context.text(this.font, "Меню / Пауза", c3x + 10, statsY + 26, COL_TEXT_MUTED, false);

        int featY = winY + 146;
        drawCard(context, cx, featY, cw, 110);
        context.text(this.font, "Активные модули (Anarchy 26.3)", cx + 12, featY + 10, COL_TEXT_PRIMARY, false);

        String[] items = {
                "5.3: Авто-сверка /iphist по /24 подсети (3 красных ника)",
                "6.1 (мут 2ч) и 6.3 (бан 2д) в чате + авто /realname для ~",
                "/ww: ccheck -> tp -> сообщение -> таймер 05:00 + авто-лив",
                "Тихие наказания (-s) в панелях 5.1 и Многократа"
        };
        for (int i = 0; i < items.length; i++) {
            int iy = featY + 28 + i * 19;
            drawCheckIcon(context, cx + 12, iy, COL_SUCCESS);
            context.text(this.font, items[i], cx + 25, iy, COL_TEXT_MUTED, false);
        }
    }

    private void renderRule51(GuiGraphicsExtractor context, int cx, int cw) {
        context.text(this.font, "Ник нарушителя (выдача бана 5.1 на server:anarchy):", cx, winY + 43, COL_TEXT_MUTED, false);
    }

    private void renderMultiple(GuiGraphicsExtractor context, int cx, int cw) {
        context.text(this.font, "Ник нарушителя (выбор срока многократа):", cx, winY + 43, COL_TEXT_MUTED, false);
    }

    private void renderSettings(GuiGraphicsExtractor context, int cx, int cw) {
        drawCard(context, cx, winY + 42, cw, 50);
        String regTitle = "Ник хелпера (" + DatabaseManager.getState().label + ")";
        int titleCol = DatabaseManager.isAuthorized() ? COL_SUCCESS : COL_WARNING;
        context.text(this.font, regTitle, cx + 10, winY + 50, titleCol, false);

        drawCard(context, cx, winY + 98, cw, 32);
        context.text(this.font, "Мониторинг чата и буфера обмена", cx + 10, winY + 110, COL_TEXT_PRIMARY, false);

        drawCard(context, cx, winY + 136, cw, 36);
        context.text(this.font, "Модератор для /ww:", cx + 10, winY + 150, COL_TEXT_PRIMARY, false);

        drawCard(context, cx, winY + 178, cw, 38);
        context.text(this.font, "Клавиши:", cx + 10, winY + 193, COL_TEXT_PRIMARY, false);
        String bindsInfo = "[" + AutoModerClient.getMenuKeyName() + "] / [" + AutoModerClient.getToggleKeyName() + "]";
        context.text(this.font, bindsInfo, cx + 65, winY + 193, COL_TEXT_MUTED, false);
    }

    private static void drawCard(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, COL_CARD_BG);
        drawBorder(ctx, x, y, w, h, COL_BORDER);
    }

    private static void drawBorder(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static String trimText(String text, int maxChars) {
        if (text.length() <= maxChars) return text;
        return text.substring(0, Math.max(0, maxChars - 1)) + "…";
    }

    private static void drawShieldIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 2, y + 1, x + 10, y + 3, col);
        ctx.fill(x + 1, y + 3, x + 11, y + 8, col);
        ctx.fill(x + 2, y + 8, x + 10, y + 10, col);
        ctx.fill(x + 4, y + 10, x + 8, y + 12, col);
        ctx.fill(x + 5, y + 12, x + 7, y + 13, col);
    }

    private static void drawShieldSmallIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 2, y + 1, x + 8, y + 2, col);
        ctx.fill(x + 1, y + 2, x + 9, y + 6, col);
        ctx.fill(x + 2, y + 6, x + 8, y + 8, col);
        ctx.fill(x + 4, y + 8, x + 6, y + 9, col);
    }

    private static void drawHomeIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 4, y + 1, x + 6, y + 2, col);
        ctx.fill(x + 3, y + 2, x + 7, y + 3, col);
        ctx.fill(x + 2, y + 3, x + 8, y + 4, col);
        ctx.fill(x + 1, y + 4, x + 9, y + 5, col);
        ctx.fill(x + 2, y + 5, x + 8, y + 9, col);
        ctx.fill(x + 4, y + 6, x + 6, y + 9, COL_SIDEBAR_BG);
    }

    private static void drawSettingsIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 4, y, x + 6, y + 10, col);
        ctx.fill(x, y + 4, x + 10, y + 6, col);
        ctx.fill(x + 2, y + 2, x + 8, y + 8, col);
        ctx.fill(x + 4, y + 4, x + 6, y + 6, COL_SIDEBAR_BG);
    }

    private static void drawRulesIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        drawBorder(ctx, x + 1, y, 8, 10, col);
        ctx.fill(x + 3, y + 2, x + 7, y + 3, col);
        ctx.fill(x + 3, y + 4, x + 7, y + 5, col);
        ctx.fill(x + 3, y + 6, x + 6, y + 7, col);
    }

    private static void drawUserIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 3, y + 1, x + 7, y + 4, col);
        ctx.fill(x + 2, y + 5, x + 8, y + 6, col);
        ctx.fill(x + 1, y + 6, x + 9, y + 9, col);
    }

    private static void drawChatIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 1, y + 1, x + 9, y + 7, col);
        ctx.fill(x + 2, y + 7, x + 4, y + 9, col);
    }

    private static void drawKeyIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        drawBorder(ctx, x + 1, y + 2, 4, 4, col);
        ctx.fill(x + 5, y + 3, x + 9, y + 4, col);
        ctx.fill(x + 7, y + 4, x + 8, y + 6, col);
        ctx.fill(x + 8, y + 4, x + 9, y + 6, col);
    }

    private static void drawCheckIcon(GuiGraphicsExtractor ctx, int x, int y, int col) {
        ctx.fill(x + 1, y + 4, x + 2, y + 6, col);
        ctx.fill(x + 2, y + 5, x + 4, y + 7, col);
        ctx.fill(x + 4, y + 4, x + 5, y + 6, col);
        ctx.fill(x + 5, y + 3, x + 6, y + 5, col);
        ctx.fill(x + 6, y + 2, x + 7, y + 4, col);
        ctx.fill(x + 7, y + 1, x + 8, y + 3, col);
    }
}
