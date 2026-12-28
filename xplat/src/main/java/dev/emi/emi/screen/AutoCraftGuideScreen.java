package dev.emi.emi.screen;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.runtime.EmiFavoriteGroups;
import dev.emi.emi.widget.RecipeOverlayButtonWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

/** Client-only reference. A group opened from its handle can also start the normal EMI jobs. */
final class AutoCraftGuideScreen extends Screen {
	private interface Icon {
		void draw(DrawContext draw, int x, int y);
	}

	private record Chapter(String key, Icon... icons) {}
	private record Row(Icon icon, List<OrderedText> heading, List<OrderedText> body, int y) {}

	private static Icon item(Item item) {
		ItemStack stack = new ItemStack(item);
		return (draw, x, y) -> draw.drawItem(stack, x, y);
	}

	private static final Chapter TREE = new Chapter("tree", AutoCraftGuideScreen::drawHeart,
		AutoCraftGuideScreen::drawBookmark, AutoCraftGuideScreen::drawHandle, item(Items.CRAFTING_TABLE));
	private static final Chapter CRAFT = new Chapter("craft", item(Items.CRAFTING_TABLE), item(Items.HOPPER),
		item(Items.STICK), item(Items.REDSTONE_TORCH));
	private static final Chapter HELP = new Chapter("help", item(Items.MAP), item(Items.IRON_PICKAXE),
		item(Items.BARRIER), item(Items.CLOCK));
	private static final List<Chapter> CHAPTERS = List.of(
		new Chapter("start", item(Items.WRITABLE_BOOK), AutoCraftGuideScreen::drawBookmark,
			AutoCraftGuideScreen::drawHandle, item(Items.CRAFTING_TABLE)),
		TREE,
		new Chapter("group", item(Items.PAPER), item(Items.CHEST), item(Items.CHAIN), item(Items.OAK_SAPLING)),
		CRAFT,
		new Chapter("me", item(Items.ENDER_CHEST), item(Items.MINECART), item(Items.COMPARATOR), item(Items.SPYGLASS)),
		HELP
	);
	private final Screen parent;
	@Nullable private final EmiRecipe example;
	@Nullable private final EmiRecipe conveyor;
	private final boolean lesson;
	@Nullable private final EmiFavoriteGroups.Group group;
	private final int steps;
	private final List<Row> rows = new ArrayList<>();
	private final ButtonWidget[] tabs = new ButtonWidget[CHAPTERS.size()];
	private ButtonWidget previous, next, craftAll, start;
	private int page, left, top, panelWidth, bottom, bodyTop, bodyBottom, scroll, maxScroll;

	AutoCraftGuideScreen(Screen parent, @Nullable EmiFavoriteGroups.Group group, int steps) {
		super(label("title"));
		this.parent = parent;
		this.example = AutoCraftTutorial.example();
		this.conveyor = AutoCraftTutorial.conveyor(example);
		this.lesson = AutoCraftTutorial.ready(group);
		this.group = group;
		this.steps = steps;
		if (group != null) {
			// A group already exists. Go directly to the actions or explain why they are disabled.
			page = CHAPTERS.indexOf(steps == 0 ? HELP : CRAFT);
		}
	}

	private static Text label(String key, Object... args) {
		return Text.translatable("emi.autocraft." + key, args);
	}

	@Override
	protected void init() {
		panelWidth = Math.min(412, width - 12);
		left = (width - panelWidth) / 2;
		top = Math.max(5, (height - (group == null ? 300 : 326)) / 2);
		bottom = height - top;
		bodyTop = top + 50;
		bodyBottom = bottom - (group == null ? 32 : 58);
		if (lesson) bodyBottom -= 27;
		int inner = panelWidth - 16;
		for (int i = 0; i < tabs.length; i++) {
			int index = i;
			int x = inner * i / tabs.length;
			int w = inner * (i + 1) / tabs.length - x;
			tabs[i] = addDrawableChild(EmiPort.newButton(left + 9 + x, top + 24, w - 2, 19,
				label(CHAPTERS.get(i).key + ".tab"), b -> showPage(index)));
		}
		previous = addDrawableChild(EmiPort.newButton(left + 9, bottom - 25, 50, 18,
			Text.literal("<"), b -> showPage(page - 1)));
		next = addDrawableChild(EmiPort.newButton(left + panelWidth - 59, bottom - 25, 50, 18,
			Text.literal(">"), b -> showPage(page + 1)));
		previous.setTooltip(Tooltip.of(label("previous")));
		next.setTooltip(Tooltip.of(label("next")));
		addDrawableChild(EmiPort.newButton(width / 2 - 54, bottom - 25, 108, 18,
			label("back"), b -> close()));
		if (group != null) {
			int w = Math.min(123, (inner - 84) / 2);
			addCraftButton(left + panelWidth - 12 - 2 * w, w, false);
			addCraftButton(left + panelWidth - 9 - w, w, true);
		}
		if (lesson) {
			addDrawableChild(EmiPort.newButton(left + panelWidth - 122, top + 4, 113, 18, label("lesson.stop"), b -> {
				AutoCraftTutorial.stop();
				close();
			}));
		} else if (example != null) {
			start = addDrawableChild(EmiPort.newButton(left + panelWidth - 122, top + 4, 113, 18,
				label("lesson.start"), b -> {
					EmiRecipe goal = lessonGoal();
					if (goal == null) return;
					close();
					if (client.currentScreen == parent) AutoCraftTutorial.begin(goal, goal == conveyor ? example : null);
				}));
		}
		showPage(page);
	}

	private void addCraftButton(int x, int w, boolean missing) {
		ButtonWidget button = addDrawableChild(EmiPort.newButton(x, bottom - 51, w, 20,
			label(missing ? "run_missing" : "run_all"), b -> {
				close();
				if (client.currentScreen == parent && EmiFavoriteGroups.groups().contains(group)) {
					FavoriteGroupSidebar.startCraft(group, missing);
				}
			}));
		button.active = steps > 0;
		if (!missing) craftAll = button;
		button.setTooltip(Tooltip.of(label(steps == 0 ? "empty_plan" : missing ? "craft.2.body" : "craft.1.body")));
	}

	private @Nullable EmiRecipe lessonGoal() {
		return CHAPTERS.get(page) == TREE ? conveyor : example;
	}

	private void showPage(int index) {
		page = MathHelper.clamp(index, 0, tabs.length - 1);
		previous.active = page > 0;
		next.active = page < tabs.length - 1;
		for (int i = 0; i < tabs.length; i++) {
			tabs[i].active = i != page;
		}
		Chapter chapter = CHAPTERS.get(page);
		if (start != null) {
			EmiRecipe goal = lessonGoal();
			start.visible = goal != null;
			if (goal != null) {
				start.setTooltip(Tooltip.of(label(chapter == TREE ? "lesson.tree.hint" : "lesson.hint",
					goal.getOutputs().get(0).getName())));
			}
		}
		rows.clear();
		int y = 0;
		int wrap = panelWidth - 62;
		for (int i = 0; i < chapter.icons.length; i++) {
			String key = chapter.key + "." + (i + 1);
			var heading = textRenderer.wrapLines(label(key + ".title"), wrap);
			boolean intro = page == 0 && i == 0 && conveyor != null;
			boolean materials = chapter == TREE && i == 3 && conveyor != null;
			var body = textRenderer.wrapLines(label(key + (intro || materials ? ".lesson" : ".body")), wrap);
			rows.add(new Row(chapter.icons[i], heading, body, y));
			y += 15 + (heading.size() + body.size()) * (textRenderer.fontHeight + 1);
		}
		scroll = 0;
		maxScroll = Math.max(0, y - 3 - (bodyBottom - bodyTop));
	}

	private static void drawHeart(DrawContext draw, int x, int y) {
		draw.drawTexture(EmiRenderHelper.BUTTONS, x + 2, y + 2, 48, 36, 12, 12);
	}

	private static void drawBookmark(DrawContext draw, int x, int y) {
		RecipeOverlayButtonWidget.drawIcon(draw, x + 2, y + 2, false, false);
	}

	private static void drawHandle(DrawContext draw, int x, int y) {
		draw.fill(x + 2, y + 2, x + 14, y + 14, 0xFF55FF55);
		draw.fill(x + 3, y + 3, x + 13, y + 13, 0xFF101010);
		for (int dx = 5; dx <= 9; dx += 4) {
			for (int dy = 5; dy <= 9; dy += 4) {
				draw.fill(x + dx, y + dy, x + dx + 2, y + dy + 2, 0xFF55FF55);
			}
		}
	}

	@Override
	public void render(DrawContext draw, int mouseX, int mouseY, float delta) {
		renderBackground(draw);
		int right = left + panelWidth;
		draw.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF090B0E);
		draw.fill(left, top, right, bottom, 0xFF252930);
		draw.fill(left, top, right, top + 2, 0xFF6DDBC7);
		draw.drawTextWithShadow(textRenderer, title, left + 10, top + 9, 0xFFFFFF);
		if (!lesson) {
			String counter = (page + 1) + " / " + tabs.length;
			draw.drawTextWithShadow(textRenderer, counter, left + 20 + textRenderer.getWidth(title), top + 9, 0xB7C7CE);
			EmiRecipe goal = lessonGoal();
			if (goal != null) draw.drawItem(goal.getOutputs().get(0).getItemStack(), right - 142, top + 5);
		}
		ButtonWidget tab = tabs[page];
		draw.fill(tab.getX(), top + 43, tab.getX() + tab.getWidth(), top + 45, 0xFF6DDBC7);
		draw.fill(left + 8, bodyTop, right - 8, bodyBottom, 0xFF15191F);
		draw.enableScissor(left + 8, bodyTop, right - 8, bodyBottom);
		try {
			for (Row row : rows) {
				int y = bodyTop + row.y - scroll;
				if (y >= bodyBottom) break;
				if (row.y > 0) draw.fill(left + 17, y, right - 17, y + 1, 0xFF303943);
				row.icon.draw(draw, left + 17, y + 9);
				y += 7;
				for (OrderedText line : row.heading) {
					draw.drawTextWithShadow(textRenderer, line, left + 41, y, 0x85E8D4);
					y += textRenderer.fontHeight + 1;
				}
				y += 2;
				for (OrderedText line : row.body) {
					draw.drawText(textRenderer, line, left + 41, y, 0xE2E6EB, false);
					y += textRenderer.fontHeight + 1;
				}
			}
		} finally {
			draw.disableScissor();
		}
		if (maxScroll > 0) {
			int height = bodyBottom - bodyTop;
			int thumb = Math.max(8, height * height / (height + maxScroll));
			int y = bodyTop + scroll * (height - thumb) / maxScroll;
			draw.fill(right - 12, y, right - 9, y + thumb, 0xFF6DDBC7);
		}
		if (group != null && !lesson) {
			draw.drawTextWithShadow(textRenderer, label("steps", steps), left + 10, bottom - 45, 0xFFCE73);
		}
		super.render(draw, mouseX, mouseY, delta);
		if (lesson && AutoCraftTutorial.ready(group)) {
			AutoCraftTutorial.highlight(draw, new Bounds(craftAll.getX(), craftAll.getY(), craftAll.getWidth(), craftAll.getHeight()));
			int y = bodyBottom + 4;
			String key = AutoCraftTutorial.treeLesson() ? "lesson.tree.confirm" : "lesson.confirm";
			for (var line : textRenderer.wrapLines(label(key), panelWidth - 22)) {
				draw.drawTextWithShadow(textRenderer, line, left + 11, y, 0xFFCE73);
				y += 10;
			}
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double amount) {
		scroll = MathHelper.clamp(scroll - (int) Math.round(amount * 24), 0, maxScroll);
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		switch (keyCode) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> showPage(page - 1);
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> showPage(page + 1);
			case GLFW.GLFW_KEY_UP -> scroll = Math.max(0, scroll - 15);
			case GLFW.GLFW_KEY_DOWN -> scroll = Math.min(maxScroll, scroll + 15);
			default -> {
				if (!client.options.inventoryKey.matchesKey(keyCode, scanCode)) {
					return super.keyPressed(keyCode, scanCode, modifiers);
				}
				close();
			}
		}
		return true;
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
