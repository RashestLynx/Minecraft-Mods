package dev.flintfall;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeHolder;

/** The handbook: search on the left, how to make, find or use the item on the right. */
public class HandbookScreen extends Screen {
    static final int INK = 0xff3b2c1e, FAINT = 0xff86704f, PAPER = 0xffe9dcbc, EDGE = 0xff6b4a2c, SLOT = 0xffd3c199, HOVER = 0xfff6ecd2, MARK = 0xffb5562a, COLS = 6;
    static final List<String> TABS = List.of("all", "gear", "food", "blocks", "parts");
    static Handbook book; static Object bookFor; static Item open; static int tab; static String query = "";
    final Deque<Item> trail = new ArrayDeque<>(); final List<Item> shown = new ArrayList<>(); EditBox search; int left, top, w, h, scroll, page; boolean uses;
    /** What is under the mouse this frame. */
    ItemStack hovered = ItemStack.EMPTY;
    public HandbookScreen(Item at) { super(Component.translatable("handbook.flintfall.title")); if (at != null) open = at; }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() {
        var m = Minecraft.getInstance(); if (book == null || bookFor != m.getConnection()) { book = new Handbook(recipes(), m.level); bookFor = m.getConnection(); }
        w = Math.min(width - 16, 400); h = Math.min(height - 40, 236); left = (width - w) / 2; top = (height - h) / 2 + 8;
        search = new EditBox(font, left + 8, top + 8, COLS * 18 + 8, 14, Component.translatable("handbook.flintfall.search")); search.setValue(query); search.setHint(Component.translatable("handbook.flintfall.search").withStyle(ChatFormatting.GRAY)); search.setResponder(s -> { query = s; scroll = 0; filter(); }); addRenderableWidget(search);
        for (int i = 0; i < TABS.size(); i++) { int k = i; addRenderableWidget(Button.builder(Component.translatable("handbook.flintfall.tab." + TABS.get(i)), b -> { tab = k; scroll = 0; filter(); }).bounds(left + i * 52, top - 18, 50, 16).build()); }
        int x = left + COLS * 18 + 26, by = top + h - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(x, by, 18, 16).build()); addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(x + 62, by, 18, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("handbook.flintfall.toggle"), b -> { uses = !uses; page = 0; }).bounds(x + 86, by, 76, 16).build()); addRenderableWidget(Button.builder(Component.translatable("handbook.flintfall.back"), b -> back()).bounds(left + w - 48, by, 40, 16).build());
        filter(); if (open == null) open = Flintfall.item("flint_axe");
    }
    static String tabOf(Item i) {
        if (i instanceof BlockItem && !(i instanceof ItemNameBlockItem)) return "blocks"; if (i.components().has(net.minecraft.core.component.DataComponents.FOOD) || i == Flintfall.item("meal")) return "food";
        return new ItemStack(i).has(net.minecraft.core.component.DataComponents.EQUIPPABLE) || new ItemStack(i).isDamageableItem() || i instanceof ArrowItem ? "gear" : "parts";
    }
    void filter() { shown.clear(); String q = query.toLowerCase(Locale.ROOT).trim(); for (Item i : Handbook.pages()) if ((tab == 0 || tabOf(i).equals(TABS.get(tab))) && (q.isEmpty() || new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q))) shown.add(i); }
    void go(Item i) { if (i == open) return; trail.push(open); open = i; page = 0; uses = false; }
    void back() { if (!trail.isEmpty()) { open = trail.pop(); page = 0; uses = false; } }
    List<Handbook.Way> ways() { return uses ? book.using(open) : book.making(open); }
    void turn(int d) { int n = ways().size(); if (n > 0) page = Math.floorMod(page + d, n); }
    int rows() { return (h - 34) / 18; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt); g.fill(left - 2, top - 2, left + w + 2, top + h + 2, EDGE); g.fill(left, top, left + w, top + h, PAPER); int x = left + COLS * 18 + 20; g.fill(x - 1, top + 6, x, top + h - 6, FAINT);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); hovered = ItemStack.EMPTY; int gx = left + 8, gy = top + 28;
        for (int i = 0; i < rows() * COLS && i + scroll * COLS < shown.size(); i++) { Item it = shown.get(i + scroll * COLS); slot(g, new ItemStack(it), gx + i % COLS * 18, gy + i / COLS * 18, mx, my, it == open); }
        int max = maxScroll(); if (max > 0) { int len = rows() * 18, bar = Math.max(10, len / (max + 1)); int y = gy + (len - bar) * scroll / max; g.fill(gx + COLS * 18 + 2, gy, gx + COLS * 18 + 5, gy + len, SLOT); g.fill(gx + COLS * 18 + 2, y, gx + COLS * 18 + 5, y + bar, FAINT); }
        if (shown.isEmpty()) g.drawWordWrap(font, Component.translatable("handbook.flintfall.nothing"), gx, gy + 6, COLS * 18, FAINT, false);
        page(g, left + COLS * 18 + 28, top + 8, w - COLS * 18 - 36, mx, my);
        if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
    }
    int maxScroll() { return Math.max(0, (shown.size() + COLS - 1) / COLS - rows()); }
    void slot(GuiGraphics g, ItemStack s, int x, int y, int mx, int my, boolean mark) {
        boolean over = mx >= x && mx < x + 18 && my >= y && my < y + 18; g.fill(x, y, x + 17, y + 17, mark ? MARK : over ? HOVER : SLOT); if (mark) g.fill(x + 1, y + 1, x + 16, y + 16, HOVER);
        if (s.isEmpty()) return; g.renderItem(s, x, y); g.renderItemDecorations(font, s, x, y); if (over) hovered = s;
    }
    static ItemStack pick(List<ItemStack> l) { return l.isEmpty() ? ItemStack.EMPTY : l.get((int) (System.currentTimeMillis() / 900 % l.size())); }
    void page(GuiGraphics g, int x, int y, int pw, int mx, int my) {
        ItemStack s = new ItemStack(open); g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(1.5f, 1.5f); g.renderItem(s, 0, 0); g.pose().popMatrix();
        var name = font.split(s.getHoverName(), pw - 30); for (int i = 0; i < Math.min(2, name.size()); i++) g.drawString(font, name.get(i), x + 30, y + 3 + i * 10, INK, false);
        y += 30; var list = ways(); String found = Handbook.foundKey(open);
        if (!uses && I18n.exists(found)) { Component c = Component.translatable(found); g.drawWordWrap(font, c, x, y, pw, INK, false); y += font.wordWrapHeight(c, pw) + 6; }
        if (list.isEmpty()) { if (uses || !I18n.exists(found)) g.drawWordWrap(font, Component.translatable(uses ? "handbook.flintfall.no_use" : "handbook.flintfall.no_way"), x, y, pw, FAINT, false); return; }
        page = Math.min(page, list.size() - 1); var r = list.get(page); String of = (page + 1) + "/" + list.size(); g.drawString(font, of, x + 40 - font.width(of) / 2 - 2, top + h - 18, INK, false);
        g.drawString(font, Component.translatable("handbook.flintfall.kind." + r.kind()).withStyle(ChatFormatting.BOLD), x, y, MARK, false); y += 12;
        int cols = Math.max(1, r.kind().equals("craft") ? r.width() : Math.min(3, r.in().size())), rowsN = (r.in().size() + cols - 1) / cols;
        for (int i = 0; i < r.in().size(); i++) slot(g, pick(r.in().get(i)), x + i % cols * 18, y + i / cols * 18, mx, my, false);
        int ax = x + cols * 18 + 4, ay = y + rowsN * 9 - 9; g.drawString(font, "\u2192", ax + 2, ay + 5, INK, false); slot(g, r.out(), ax + 16, ay, mx, my, false); int used = rowsN * 18;
        if (r.mask() != 0) { int ox = ax + 42, c = pw - (ox - x) >= 48 ? 6 : 5; for (int i = 0; i < 64; i++) g.fill(ox + i % 8 * c, y + i / 8 * c, ox + i % 8 * c + c - 1, y + i / 8 * c + c - 1, (r.mask() >>> i & 1) != 0 ? INK : SLOT); used = Math.max(used, 8 * c); }
        y += used + 6; g.drawWordWrap(font, Component.translatable("handbook.flintfall.how." + r.kind()), x, y, pw, FAINT, false);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) { if (super.mouseClicked(e, twice)) return true; if (!hovered.isEmpty()) { go(hovered.getItem()); if (e.button() == 1) uses = true; return true; } return false; }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (mx < left + COLS * 18 + 20) scroll = Mth.clamp(scroll - (int) Math.signum(dy), 0, maxScroll()); else turn(-(int) Math.signum(dy)); return true; }
    @Override public boolean keyPressed(KeyEvent e) { if (!search.isFocused() && OPEN.matches(e)) { onClose(); return true; } if (!search.isFocused() && e.key() == InputConstants.KEY_BACKSPACE) { back(); return true; } return super.keyPressed(e); }

    public static final KeyMapping OPEN = new KeyMapping("key.flintfall.handbook", InputConstants.KEY_H, KeyMapping.Category.INVENTORY);
    static Collection<RecipeHolder<?>> sent = List.of();
    /** At home the recipes are at hand; a server sends them over when you join. */
    static Collection<RecipeHolder<?>> recipes() { var home = Minecraft.getInstance().getSingleplayerServer(); return home != null ? home.getRecipeManager().getRecipes() : sent; }
    static void register() {
        KeyBindingHelper.registerKeyBinding(OPEN);
        ClientRecipeSynchronizedEvent.EVENT.register((m, r) -> { sent = r.recipes(); book = null; });
        ClientTickEvents.END_CLIENT_TICK.register(m -> { while (OPEN.consumeClick()) if (m.screen == null && m.level != null && m.player != null) { Item held = m.player.getMainHandItem().getItem(); m.setScreen(new HandbookScreen(held == Items.AIR ? null : held)); } });
        // Pressing the key over an item in any inventory opens its page.
        ScreenEvents.BEFORE_INIT.register((m, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> s)) return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((x, key) -> {
                var slot = ((dev.livingseasons.mixin.client.HoveredSlot) s).stoneAge$hovered();
                if (!OPEN.matches(key) || slot == null || !slot.hasItem() || s.getFocused() instanceof EditBox || s.getFocused() instanceof RecipeBookComponent<?>) return true;
                Item i = slot.getItem().getItem(); m.player.closeContainer(); m.setScreen(new HandbookScreen(i)); return false;
            });
        });
    }
}
