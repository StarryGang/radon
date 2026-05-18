package radon.auth.ui;

import radon.auth.AuthService;
import radon.auth.model.KeyType;
import radon.auth.model.LaunchAuthState;
import radon.auth.model.UserData;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class AuthPanelScreen extends Screen {
    private static final int PANEL_WIDTH = 352;
    private static final int PANEL_HEIGHT = 258;
    private static final int INPUT_HEIGHT = 34;
    private static final int BACKDROP = 0xF00A0D14;
    private static final int PANEL_FILL = 0xF0141821;
    private static final int PANEL_OUTLINE = 0xFF2E6DD8;
    private static final int HEADER_FILL = 0xFF132033;
    private static final int HEADER_ACCENT = 0xFF3A86FF;
    private static final int INPUT_FILL = 0xFF0C131E;
    private static final int INPUT_FILL_FOCUSED = 0xFF101A29;
    private static final int INPUT_OUTLINE = 0xFF274367;
    private static final int INPUT_OUTLINE_FOCUSED = 0xFF3A86FF;
    private static final int TITLE_TEXT = 0xFFF3F7FF;
    private static final int BODY_TEXT = 0xFFC1D2EA;
    private static final int MUTED_TEXT = 0xFF8AA1C2;

    private final AuthService authService;
    private final Screen returnScreen;
    private String licenseKey = "";
    private TextFieldWidget licenseField;
    private ButtonWidget activateButton;
    private ButtonWidget retryButton;
    private boolean closing;
    private boolean syncingFieldText;
    private long closeStartedAt;
    private int layoutWidth = -1;
    private int layoutHeight = -1;

    public AuthPanelScreen(AuthService authService, Screen returnScreen) {
        super(Text.literal("Radon Authentication"));
        this.authService = authService;
        this.returnScreen = returnScreen;
    }

    @Override
    protected void init() {
        this.layoutWidth = this.width;
        this.layoutHeight = this.height;
        int panelX = getPanelX();
        int panelY = getPanelY();
        int inputX = panelX + 22;
        int inputY = panelY + 94;
        int inputWidth = PANEL_WIDTH - 44;

        this.licenseField = new TextFieldWidget(this.textRenderer, inputX + 10, inputY + 8, inputWidth - 20, 18, Text.literal("License Key"));
        this.licenseField.setMaxLength(96);
        this.licenseField.setDrawsBackground(false);
        this.licenseField.setFocusUnlocked(true);
        this.licenseField.setFocused(true);
        this.licenseField.setTextPredicate(value -> value == null || value.matches("[A-Za-z0-9\\-]*"));
        syncLicenseField(this.licenseKey);
        this.licenseField.setChangedListener(this::onLicenseFieldChanged);
        this.addDrawableChild(this.licenseField);
        this.setInitialFocus(this.licenseField);

        this.activateButton = this.addDrawableChild(ButtonWidget.builder(Text.literal("Activate Key"), button -> submitActivation())
            .dimensions(inputX, panelY + 150, inputWidth, 22)
            .build());
        this.retryButton = this.addDrawableChild(ButtonWidget.builder(Text.literal("Retry"), button -> authService.initializeAsync(true))
            .dimensions(inputX, panelY + 182, inputWidth, 20)
            .build());
    }

    @Override
    public void tick() {
        ensureLayout();
        authService.processScheduledExit();

        if (authService.isAuthenticated() && !closing) {
            closing = true;
            closeStartedAt = System.currentTimeMillis();
        }

        if (closing && System.currentTimeMillis() - closeStartedAt >= 500L && this.client != null) {
            this.client.setScreen(returnScreen);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int inputX = getPanelX() + 22;
        int inputY = getPanelY() + 94;
        int inputWidth = PANEL_WIDTH - 44;

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
            && mouseX >= inputX && mouseX <= inputX + inputWidth
            && mouseY >= inputY && mouseY <= inputY + INPUT_HEIGHT) {
            if (this.licenseField != null) {
                this.licenseField.setFocused(true);
                this.setFocused(this.licenseField);
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (this.licenseField != null && this.licenseField.charTyped(chr, modifiers)) {
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (authService.isAuthenticated()) {
                close();
            }
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submitActivation();
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_TAB) {
            if (this.licenseField != null) {
                boolean focused = !this.licenseField.isFocused();
                this.licenseField.setFocused(focused);
                if (focused) {
                    this.setFocused(this.licenseField);
                }
            }
            return true;
        }

        if (this.licenseField != null && this.licenseField.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        if (this.client != null && authService.isAuthenticated()) {
            this.client.setScreen(returnScreen);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (ensureLayout()) {
            return;
        }
        context.fill(0, 0, this.width, this.height, BACKDROP);

        int panelX = getPanelX();
        int panelY = getPanelY();
        int inputX = panelX + 22;
        int inputY = panelY + 94;
        int inputWidth = PANEL_WIDTH - 44;
        boolean inputFocused = this.licenseField != null && this.licenseField.isFocused();
        boolean busy = isBusy();

        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, PANEL_FILL);
        context.drawBorder(panelX, panelY, PANEL_WIDTH, PANEL_HEIGHT, PANEL_OUTLINE);
        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 32, HEADER_FILL);
        context.fill(panelX, panelY + 32, panelX + PANEL_WIDTH, panelY + 33, HEADER_ACCENT);
        context.fill(inputX, inputY, inputX + inputWidth, inputY + INPUT_HEIGHT, inputFocused ? INPUT_FILL_FOCUSED : INPUT_FILL);
        context.drawBorder(inputX, inputY, inputWidth, INPUT_HEIGHT, inputFocused ? INPUT_OUTLINE_FOCUSED : INPUT_OUTLINE);

        if (this.licenseField != null) {
            this.licenseField.setEditable(!busy);
            this.licenseField.setEditableColor(TITLE_TEXT);
            this.licenseField.setUneditableColor(MUTED_TEXT);
        }
        if (this.activateButton != null) {
            this.activateButton.active = !busy && !licenseKey.isBlank();
        }
        if (this.retryButton != null) {
            this.retryButton.active = !busy;
        }

        super.render(context, mouseX, mouseY, delta);

        drawCenteredText(context, "Radon License", this.width / 2, panelY + 11, TITLE_TEXT);
        drawCenteredText(context, "Authenticate before entering the menu", this.width / 2, panelY + 44, BODY_TEXT);
        context.drawText(this.textRenderer, "License Key", inputX, inputY - 13, BODY_TEXT, false);
        if (this.licenseField != null && this.licenseField.getText().isEmpty()) {
            context.drawText(this.textRenderer, "ENTER LICENSE KEY", inputX + 12, inputY + 13, MUTED_TEXT, false);
        }

        String rememberedUser = authService.getRememberedUsername();
        String rememberedPlan = authService.getRememberedPlanLabel();
        if (!rememberedUser.isBlank()) {
            context.drawText(this.textRenderer, "Last session", inputX, panelY + 67, BODY_TEXT, false);
            context.drawText(this.textRenderer, trimToWidth(rememberedUser + (rememberedPlan.isBlank() ? "" : " | " + rememberedPlan), inputWidth),
                inputX + 66, panelY + 67, MUTED_TEXT, false);
        }

        context.drawText(this.textRenderer, "Status", inputX, panelY + 214, BODY_TEXT, false);
        context.drawText(this.textRenderer, trimToWidth(authService.getStatusMessage(), inputWidth - 48), inputX + 48, panelY + 214,
            authService.getStatusColor(), false);

        UserData userData = authService.getAuthenticatedUser();
        if (userData != null) {
            context.drawText(this.textRenderer, "User", inputX, panelY + 230, BODY_TEXT, false);
            context.drawText(this.textRenderer, trimToWidth(userData.username(), 116), inputX + 34, panelY + 230, TITLE_TEXT, false);
            context.drawText(this.textRenderer, "Plan", inputX + 170, panelY + 230, BODY_TEXT, false);
            context.drawText(this.textRenderer, trimToWidth(authService.getPlanLabel(), 100), inputX + 204, panelY + 230,
                userData.keyType() == KeyType.LIFETIME ? 0xFF8EE7FF : 0xFFAAC8FF, false);
        }

        if (authService.getLaunchState() == LaunchAuthState.EXITING) {
            context.fill(0, 0, this.width, this.height, 0xA0A40016);
            drawCenteredText(context, "Closing client...", this.width / 2, panelY + PANEL_HEIGHT + 12, 0xFFFF8A8A);
        }

        if (closing) {
            float progress = Math.min(1.0F, (System.currentTimeMillis() - closeStartedAt) / 500.0F);
            int alpha = (int) (progress * 255.0F) << 24;
            context.fill(0, 0, this.width, this.height, alpha);
        }
    }

    private void drawCenteredText(DrawContext context, String text, int centerX, int y, int color) {
        int width = this.textRenderer.getWidth(text);
        context.drawText(this.textRenderer, text, centerX - (width / 2), y, color, false);
    }

    private int getPanelX() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int getPanelY() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void submitActivation() {
        if (isBusy()) {
            return;
        }

        if (this.licenseField != null) {
            this.licenseKey = normalizeLicenseKeyInput(this.licenseField.getText());
        }

        String normalizedKey = this.licenseKey == null ? "" : this.licenseKey.replaceAll("\\s+", "");
        if (normalizedKey.isBlank()) {
            return;
        }

        this.licenseKey = normalizedKey;
        if (this.licenseField != null) {
            syncLicenseField(normalizedKey);
        }
        authService.activateAsync(normalizedKey);
    }

    private void onLicenseFieldChanged(String value) {
        if (syncingFieldText) {
            this.licenseKey = value == null ? "" : value;
            return;
        }

        String normalized = normalizeLicenseKeyInput(value);
        this.licenseKey = normalized;
        if (this.licenseField != null && !normalized.equals(this.licenseField.getText())) {
            syncLicenseField(normalized);
        }
    }

    private void syncLicenseField(String value) {
        if (this.licenseField == null) {
            this.licenseKey = value == null ? "" : value;
            return;
        }

        syncingFieldText = true;
        this.licenseField.setText(value == null ? "" : value);
        this.licenseField.setCursorToEnd(false);
        syncingFieldText = false;
    }

    private String normalizeLicenseKeyInput(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9-]", "");
    }

    private String trimToWidth(String text, int width) {
        if (text == null || text.isBlank() || this.textRenderer.getWidth(text) <= width) {
            return text == null ? "" : text;
        }

        String ellipsis = "...";
        String candidate = text;
        while (candidate.length() > 3 && this.textRenderer.getWidth(candidate + ellipsis) > width) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        return candidate + ellipsis;
    }

    private boolean isBusy() {
        return authService.getLaunchState() == LaunchAuthState.CHECKING
            || authService.getLaunchState() == LaunchAuthState.BOOTSTRAPPING;
    }

    private boolean ensureLayout() {
        if (this.client == null) {
            return false;
        }

        if (this.licenseField != null && this.activateButton != null && this.retryButton != null
            && this.layoutWidth == this.width && this.layoutHeight == this.height) {
            return false;
        }

        this.clearAndInit();
        return true;
    }
}
