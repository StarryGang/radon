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

public final class AuthPanelScreen extends Screen {
    private final AuthService authService;
    private final Screen returnScreen;
    private String licenseKey = "";
    private TextFieldWidget licenseField;
    private boolean closing;
    private long closeStartedAt;

    public AuthPanelScreen(AuthService authService, Screen returnScreen) {
        super(Text.literal("Radon Authentication"));
        this.authService = authService;
        this.returnScreen = returnScreen;
    }

    @Override
    protected void init() {
        int panelWidth = 340;
        int panelHeight = 222;
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;
        int inputX = panelX + 22;
        int inputY = panelY + 94;
        int inputWidth = panelWidth - 44;

        this.licenseField = new TextFieldWidget(this.textRenderer, inputX + 8, inputY + 8, inputWidth - 16, 18, Text.literal("License Key"));
        this.licenseField.setMaxLength(96);
        this.licenseField.setDrawsBackground(false);
        this.licenseField.setFocusUnlocked(true);
        this.licenseField.setFocused(true);
        this.licenseField.setText(this.licenseKey);
        this.licenseField.setChangedListener(value -> this.licenseKey = value == null ? "" : value);
        this.addDrawableChild(this.licenseField);
        this.setInitialFocus(this.licenseField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Activate"), button -> submitActivation())
            .dimensions(inputX, panelY + 156, panelWidth - 44, 24)
            .build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Retry Connection"), button -> authService.initializeAsync(true))
            .dimensions(inputX, panelY + 186, panelWidth - 44, 20)
            .build());
    }

    @Override
    public void tick() {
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
        if (this.licenseField != null && this.licenseField.mouseClicked(mouseX, mouseY, button)) {
            this.setFocused(this.licenseField);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (this.licenseField != null && this.licenseField.charTyped(chr, modifiers)) {
            this.licenseKey = this.licenseField.getText();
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
            this.licenseKey = this.licenseField.getText();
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
        context.fill(0, 0, this.width, this.height, 0xF00A0D14);

        int panelWidth = 340;
        int panelHeight = 222;
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;
        int inputX = panelX + 22;
        int inputY = panelY + 94;
        int inputWidth = panelWidth - 44;
        int inputHeight = 34;
        boolean inputFocused = this.licenseField != null && this.licenseField.isFocused();

        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0141821);
        context.drawBorder(panelX, panelY, panelWidth, panelHeight, 0xFF2E6DD8);
        context.fill(panelX, panelY, panelX + panelWidth, panelY + 32, 0xFF132033);
        context.fill(panelX, panelY + 32, panelX + panelWidth, panelY + 33, 0xFF3A86FF);
        context.fill(inputX, inputY, inputX + inputWidth, inputY + inputHeight, inputFocused ? 0xFF101A29 : 0xFF0C131E);
        context.drawBorder(inputX, inputY, inputWidth, inputHeight, inputFocused ? 0xFF3A86FF : 0xFF274367);

        if (this.licenseField != null) {
            this.licenseField.setEditableColor(0xFFEAF0FF);
            this.licenseField.setUneditableColor(0xFF7C90AF);
        }

        super.render(context, mouseX, mouseY, delta);

        drawCenteredText(context, "Radon License", this.width / 2, panelY + 11, 0xFFF3F7FF);
        drawCenteredText(context, "Authenticate before entering the menu", this.width / 2, panelY + 44, 0xFFC1D2EA);
        context.drawText(this.textRenderer, "License Key", inputX, inputY - 13, 0xFFC1D2EA, false);

        LaunchAuthState state = authService.getLaunchState();
        String status = authService.getStatusMessage();
        context.drawText(this.textRenderer, "Status", inputX, panelY + 136, 0xFFC1D2EA, false);
        context.drawText(this.textRenderer, status, inputX + 48, panelY + 136, authService.getStatusColor(), false);

        UserData userData = authService.getAuthenticatedUser();
        if (userData != null) {
            context.drawText(this.textRenderer, "User", inputX, panelY + 68, 0xFFC1D2EA, false);
            context.drawText(this.textRenderer, userData.username(), inputX + 34, panelY + 68, 0xFFF3F7FF, false);
            context.drawText(this.textRenderer, "Rank", inputX + 160, panelY + 68, 0xFFC1D2EA, false);
            context.drawText(this.textRenderer, userData.rank().name(), inputX + 196, panelY + 68, 0xFF84B7FF, false);
            context.drawText(this.textRenderer, "Plan", inputX, panelY + 82, 0xFFC1D2EA, false);
            context.drawText(this.textRenderer, authService.getPlanLabel(), inputX + 34, panelY + 82, userData.keyType() == KeyType.LIFETIME ? 0xFF8EE7FF : 0xFFAAC8FF, false);
        }

        if (state == LaunchAuthState.EXITING) {
            context.fill(0, 0, this.width, this.height, 0xA0A40016);
            drawCenteredText(context, "Closing client...", this.width / 2, panelY + panelHeight + 12, 0xFFFF8A8A);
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

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void submitActivation() {
        if (authService.getLaunchState() == LaunchAuthState.CHECKING) {
            return;
        }
        if (this.licenseField != null) {
            this.licenseKey = this.licenseField.getText();
        }
        authService.activateAsync(this.licenseKey == null ? "" : this.licenseKey.replaceAll("\\s+", ""));
    }
}
