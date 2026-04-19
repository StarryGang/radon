package radon.auth.ui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class ExpiryWarningScreen extends Screen {
    private final Screen returnScreen;
    private final String titleText;
    private final String messageText;
    private final long openedAt = System.currentTimeMillis();

    public ExpiryWarningScreen(Screen returnScreen, String titleText, String messageText) {
        super(Text.literal(titleText));
        this.returnScreen = returnScreen;
        this.titleText = titleText;
        this.messageText = messageText;
    }

    @Override
    protected void init() {
        int panelWidth = 300;
        int panelHeight = 160;
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Continue"), button -> close())
            .dimensions(panelX + 75, panelY + 110, 150, 22)
            .build());
    }

    @Override
    public void tick() {
        if (System.currentTimeMillis() - openedAt >= 3000L) {
            close();
        }
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(returnScreen);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, 0xCC0D1728, 0xCC07111D);

        int panelWidth = 300;
        int panelHeight = 160;
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;

        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0141821);
        context.drawBorder(panelX, panelY, panelWidth, panelHeight, 0xFF2E6DD8);
        context.fill(panelX, panelY, panelX + panelWidth, panelY + 28, 0xFF132033);
        context.drawCenteredTextWithShadow(this.textRenderer, this.titleText, this.width / 2, panelY + 10, 0xFFF3F7FF);
        context.drawCenteredTextWithShadow(this.textRenderer, this.messageText, this.width / 2, panelY + 52, 0xFFD7E6FF);
        context.drawCenteredTextWithShadow(this.textRenderer, "Subscription warning", this.width / 2, panelY + 72, 0xFF6FB3FF);

        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
