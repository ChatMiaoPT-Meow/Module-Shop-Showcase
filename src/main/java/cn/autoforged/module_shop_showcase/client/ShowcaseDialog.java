package cn.autoforged.module_shop_showcase.client;

import cn.autoforged.module_shop.api.client.ItemContextMenuApi.ActionContext;
import cn.autoforged.module_shop.api.client.ShopTheme;
import cn.autoforged.module_shop.client.ui.render.*;
import cn.autoforged.module_shop_showcase.data.*;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload;
import cn.autoforged.module_shop_showcase.network.ShowcaseMutationPayload.*;
import io.github.humbleui.skija.Canvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

import static cn.autoforged.module_shop_showcase.client.Ui.*;

abstract class ShowcaseDialog extends Screen {
    final ActionContext ctx;
    final List<String> batch;
    final long session = ShowcaseClientState.session;
    final boolean hasBlueprint;
    boolean blueprint, busy;
    int x,y,w;
    private String count = "…";
    String error = "";
    private final List<Hit> hits = new ArrayList<>();
    private record Hit(int x,int y,int w,Runnable action) {}

    ShowcaseDialog(String key,ActionContext ctx,List<ActionContext> items) {
        super(label(key));
        this.ctx = ctx;
        batch = items.stream().map(i -> i.key().encode()).distinct().toList();
        hasBlueprint = batch.isEmpty() && ctx.blueprintKey()!=null && ctx.blueprintKey().isValid();
    }

    @Override protected void init() {
        w = Math.min(388,width-32);
        x = (width-w)/2;
        y = (height-204)/2;
        if (hasBlueprint) ShowcaseClientState.query(ctx.blueprintKey(), n -> count = Integer.toString(n));
        fields();
    }

    ResolvedShowcase current() {
        return ShowcaseClientState.lookup(blueprint ? null : ctx.key(),ctx.blueprintKey());
    }

    EditBox input(int top,int limit,String value,String hint) {
        var box = addRenderableWidget(new EditBox(font,x,y+top,w,19,Component.literal(hint)));
        box.setMaxLength(limit);
        box.setHint(Component.literal(hint));
        box.setValue(Objects.requireNonNullElse(value,""));
        return box;
    }

    void fields() {}
    void changeScope() {}
    abstract void body(Canvas c);
    abstract void apply();
    String submitLabel() { return tr("save"); }

    void button(Canvas c,int left,int top,int width,String title,boolean active,Runnable action) {
        Draw.fill(c,left,top,width,20,10,active ? ShopTheme.accentTint() : ShopTheme.content());
        Text.drawLine(c,title,ShopTheme.regular(),10,active ? ShopTheme.accent() : ShopTheme.text2(),
                left,top+10,width,Text.Align.CENTER);
        if (action!=null) hits.add(new Hit(left,top,width,action));
    }

    private void scope(boolean bp) {
        if (bp == blueprint) return;
        blueprint = bp;
        changeScope();
        error = "";
    }

    @Override public void render(GuiGraphics graphics,int mx,int my,float tick) {
        renderTransparentBackground(graphics);
        hits.clear();
        SkiaFrame.draw(graphics,c -> {
            ShopTheme.dialogPanel(c,x-10,y-8,w+20,220);
            text(c,title.getString(),x,y+10,w,14,ShopTheme.text());
            if (batch.isEmpty()) {
                int split = w/3;
                button(c,x,y+26,split-3,(blueprint?"○ ":"● ")+tr("entry"),!blueprint,() -> scope(false));
                button(c,x+split,y+26,w-split,hasBlueprint ?
                        (blueprint?"● ":"○ ")+tr("blueprint",count) : tr("no_bp"),
                        blueprint,hasBlueprint ? () -> scope(true) : null);
            } else text(c,tr("selected",batch.size()),x,y+36,w,11,ShopTheme.text2());
            body(c);
            text(c,error,x,y+171,w,10,ShopTheme.red());
            button(c,x,y+184,w/3,tr("cancel"),false,this::onClose);
            button(c,x+w/3+4,y+184,w-w/3-4,busy ? tr("uploading") : submitLabel(),true,this::apply);
        });
        for (var widget : renderables) widget.render(graphics,mx,my,tick);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (busy) return true;
        if (button==0) for (var hit : hits) {
            if (mx>=hit.x && mx<hit.x+hit.w && my>=hit.y && my<hit.y+20) {
                try { hit.action.run(); }
                catch (IllegalArgumentException ex) { error = tr("invalid"); }
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
    }

    void send(Op op,Object field) {
        if (session != ShowcaseClientState.session || minecraft.screen != this) return;
        var message = new ShowcaseMutationPayload(blueprint ? Scope.BLUEPRINT : Scope.ENTRY,
                ctx.key().encode(),blueprint ? ctx.blueprintKey().encode() : null,op,
                ShowcaseSavedData.JSON.toJson(field),batch);
        String encoded = ShowcaseSavedData.JSON.toJson(message);
        if (batch.size()>512 || encoded.length()>30000 ||
                encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>31000) {
            error = tr("too_large");
            busy = false;
            return;
        }
        PacketDistributor.sendToServer(message);
        onClose();
    }

    @Override public void removed() { ShowcaseClientState.cancelQuery(); }
    @Override public void onClose() { minecraft.setScreen(ctx.parentScreen()); }
    @Override public boolean isPauseScreen() { return false; }
}
