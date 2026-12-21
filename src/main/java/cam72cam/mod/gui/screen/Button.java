package cam72cam.mod.gui.screen;

import cam72cam.mod.entity.Player;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Base interactable GUI element */
public class Button implements IWidget{
    /**
     * Handler consumer, called upon clicked
     * Hand -> PRIMARY is a left-click, SECONDARY is a right-click
     * Button -> Reference of self, as it may not be fully constructed
     */
    protected BiConsumer<Player.Hand, Button> handler;

    protected final AbstractWidget button;

    /** Internal MC obj */
    private static class InternalButton extends ExtendedButton {
        private Consumer<Player.Hand> clicker = hand -> {};

        public InternalButton(int xIn, int yIn, int widthIn, int heightIn, String msg) {
            super(xIn, yIn, widthIn, heightIn, Component.literal(msg), (_) -> {});
        }

        @Override
        protected boolean isValidClickButton(MouseButtonInfo buttonInfo) {
            return buttonInfo.button() == 1 || buttonInfo.button() == 0;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (this.active && this.visible) {
                if (this.isValidClickButton(event.buttonInfo())) {
                    boolean flag = this.isMouseOver(event.x(), event.y());
                    if (flag) {
                        this.playDownSound(Minecraft.getInstance().getSoundManager());
                        clicker.accept(event.button() == 0 ? Player.Hand.PRIMARY : Player.Hand.SECONDARY);
                        return true;
                    }
                }

                return false;
            } else {
                return false;
            }
        }

        @Override
        public void onPress(InputWithModifiers input) {
            clicker.accept(Player.Hand.PRIMARY);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput p_259858_) {
            this.defaultButtonNarrationText(p_259858_);
        }
    }

    protected List<String> tooltips;

    /** Default width/height */
    public Button(IScreenBuilder builder, int x, int y, String text, BiConsumer<Player.Hand, Button> handler) {
        this(builder, x, y, 200, 20, text, handler);
    }

    @Deprecated
    public Button(IScreenBuilder builder, int x, int y, String text) {
        this(builder, x, y, 200, 20, text, (hand, button1) -> {});
    }

    /** Custom width/height */
    public Button(IScreenBuilder builder, int x, int y, int width, int height, String text, BiConsumer<Player.Hand, Button> handler) {
        this(builder,
             new InternalButton(builder.getWidth() / 2 + x, builder.getHeight() / 4 + y, width, height, text),
             handler);
    }

    @Deprecated
    public Button(IScreenBuilder builder, int x, int y, int width, int height, String text) {
        this(builder,
             new InternalButton(builder.getWidth() / 2 + x, builder.getHeight() / 4 + y, width, height, text),
             (hand, button1) -> {});
    }

    /** Internal ctr */
    Button(IScreenBuilder builder, AbstractWidget button, BiConsumer<Player.Hand, Button> handler) {
        this.button = button;
        builder.addButton(this);
        this.handler = handler;
        if (this.button instanceof InternalButton) {
            ((InternalButton) this.button).clicker = this::onClickInternal;
        }
    }

    @Override
    public void setText(String text) {
        button.setMessage(Component.literal(text));
    }

    protected void onClickInternal(Player.Hand hand) {
        onClick(hand);
    }

    AbstractWidget internal() {
        return button;
    }

    @Override
    public String getText() {
        return button.getMessage().getString();
    }

    @Override
    public void setVisible(boolean b) {
        button.visible = b;
    }

    @Override
    public boolean isVisible() {
        return button.visible;
    }

    @Override
    public void setEnabled(boolean b) {
        button.active = b;
    }

    public void setTooltip(List<String> content) {
        this.tooltips = content;
    }

    @Override
    public boolean isEnabled() {
        return button.active;
    }

    /** Internal click handler*/
    public void onClick(Player.Hand hand) {
        this.handler.accept(hand, this);
    }

    /** Called every screen draw */
    public void onUpdate() {

    }

    /** Override the text color */
    public void setTextColor(int i) {
        button.setFGColor(i);
    }

    public boolean isHovering() {
//        return button.isMouseOver(Minecraft.getInstance().mouseHelper.getMouseX(), Minecraft.getInstance().mouseHelper.getMouseY());
        //Re-wrap here as we want inactive button also get processed
        Minecraft mc = Minecraft.getInstance();
        double mouseX = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getWidth();
        double mouseY = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getHeight();
        return isVisible() && mouseX >= button.getX() && mouseX <= button.getX() + button.getWidth()
                           && mouseY >= button.getY() && mouseY <= button.getY() + button.getHeight();
    }
}
