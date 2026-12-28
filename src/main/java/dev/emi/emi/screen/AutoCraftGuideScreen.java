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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Client-only reference. A group opened from its handle can also start the normal EMI jobs. */
final class AutoCraftGuideScreen extends Screen {
	private interface Icon {
		void draw(GuiGraphics draw, int x, int y);
	}

	private record Chapter(String key, Icon... icons) {}
	private record Row(Icon icon, List<FormattedCharSequence> heading, List<FormattedCharSequence> body, int y) {}

	private static Icon item(Item item) {
		ItemStack stack = new ItemStack(item);
		return (draw, x, y) -> draw.renderItem(stack, x, y);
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
	private final Button[] tabs = new Button[CHAPTERS.size()];
	private Button previous, next, craftAll, start;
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

	private static Component label(String key, Object... args) {
		return Component.translatable("emi.autocraft." + key, args);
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
			tabs[i] = addRenderableWidget(EmiPort.newButton(left + 9 + x, top + 24, w - 2, 19,
				label(CHAPTERS.get(i).key + ".tab"), b -> showPage(index)));
		}
		previous = addRenderableWidget(EmiPort.newButton(left + 9, bottom - 25, 50, 18,
			Component.literal("<"), b -> showPage(page - 1)));
		next = addRenderableWidget(EmiPort.newButton(left + panelWidth - 59, bottom - 25, 50, 18,
			Component.literal(">"), b -> showPage(page + 1)));
		previous.setTooltip(Tooltip.create(label("previous")));
		next.setTooltip(Tooltip.create(label("next")));
		addRenderableWidget(EmiPort.newButton(width / 2 - 54, bottom - 25, 108, 18,
			label("back"), b -> onClose()));
		if (group != null) {
			int w = Math.min(123, (inner - 84) / 2);
			addCraftButton(left + panelWidth - 12 - 2 * w, w, false);
			addCraftButton(left + panelWidth - 9 - w, w, true);
		}
		if (lesson) {
			addRenderableWidget(EmiPort.newButton(left + panelWidth - 122, top + 4, 113, 18, label("lesson.stop"), b -> {
				AutoCraftTutorial.stop();
				onClose();
			}));
		} else if (example != null) {
			start = addRenderableWidget(EmiPort.newButton(left + panelWidth - 122, top + 4, 113, 18,
				label("lesson.start"), b -> {
					EmiRecipe goal = lessonGoal();
					if (goal == null) return;
					onClose();
					if (minecraft.screen == parent) AutoCraftTutorial.begin(goal, goal == conveyor ? example : null);
				}));
		}
		showPage(page);
	}

	private void addCraftButton(int x, int w, boolean missing) {
		Button button = addRenderableWidget(EmiPort.newButton(x, bottom - 51, w, 20,
			label(missing ? "run_missing" : "run_all"), b -> {
				onClose();
				if (minecraft.screen == parent && EmiFavoriteGroups.groups().contains(group)) {
					FavoriteGroupSidebar.startCraft(group, missing);
				}
			}));
		button.active = steps > 0;
		if (!missing) craftAll = button;
		button.setTooltip(Tooltip.create(label(steps == 0 ? "empty_plan" : missing ? "craft.2.body" : "craft.1.body")));
	}

	private @Nullable EmiRecipe lessonGoal() {
		return CHAPTERS.get(page) == TREE ? conveyor : example;
	}

	private void showPage(int index) {
		page = Mth.clamp(index, 0, tabs.length - 1);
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
				start.setTooltip(Tooltip.create(label(chapter == TREE ? "lesson.tree.hint" : "lesson.hint",
					goal.getOutputs().get(0).getName())));
			}
		}
		rows.clear();
		int y = 0;
		int wrap = panelWidth - 62;
		for (int i = 0; i < chapter.icons.length; i++) {
			String key = chapter.key + "." + (i + 1);
			var heading = font.split(label(key + ".title"), wrap);
			boolean intro = page == 0 && i == 0 && conveyor != null;
			boolean materials = chapter == TREE && i == 3 && conveyor != null;
			var body = font.split(label(key + (intro || materials ? ".lesson" : ".body")), wrap);
			rows.add(new Row(chapter.icons[i], heading, body, y));
			y += 15 + (heading.size() + body.size()) * (font.lineHeight + 1);
		}
		scroll = 0;
		maxScroll = Math.max(0, y - 3 - (bodyBottom - bodyTop));
	}

	private static void drawHeart(GuiGraphics draw, int x, int y) {
		draw.blit(EmiRenderHelper.BUTTONS, x + 2, y + 2, 48, 36, 12, 12);
	}

	private static void drawBookmark(GuiGraphics draw, int x, int y) {
		RecipeOverlayButtonWidget.drawIcon(draw, x + 2, y + 2, false, false);
	}

	private static void drawHandle(GuiGraphics draw, int x, int y) {
		draw.fill(x + 2, y + 2, x + 14, y + 14, 0xFF55FF55);
		draw.fill(x + 3, y + 3, x + 13, y + 13, 0xFF101010);
		for (int dx = 5; dx <= 9; dx += 4) {
			for (int dy = 5; dy <= 9; dy += 4) {
				draw.fill(x + dx, y + dy, x + dx + 2, y + dy + 2, 0xFF55FF55);
			}
		}
	}

	@Override
	public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
		renderBackground(draw);
		int right = left + panelWidth;
		draw.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF090B0E);
		draw.fill(left, top, right, bottom, 0xFF252930);
		draw.fill(left, top, right, top + 2, 0xFF6DDBC7);
		draw.drawString(font, title, left + 10, top + 9, 0xFFFFFF);
		if (!lesson) {
			String counter = (page + 1) + " / " + tabs.length;
			draw.drawString(font, counter, left + 20 + font.width(title), top + 9, 0xB7C7CE);
			EmiRecipe goal = lessonGoal();
			if (goal != null) draw.renderItem(goal.getOutputs().get(0).getItemStack(), right - 142, top + 5);
		}
		Button tab = tabs[page];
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
				for (FormattedCharSequence line : row.heading) {
					draw.drawString(font, line, left + 41, y, 0x85E8D4);
					y += font.lineHeight + 1;
				}
				y += 2;
				for (FormattedCharSequence line : row.body) {
					draw.drawString(font, line, left + 41, y, 0xE2E6EB, false);
					y += font.lineHeight + 1;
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
			draw.drawString(font, label("steps", steps), left + 10, bottom - 45, 0xFFCE73);
		}
		super.render(draw, mouseX, mouseY, delta);
		if (lesson && AutoCraftTutorial.ready(group)) {
			AutoCraftTutorial.highlight(draw, new Bounds(craftAll.getX(), craftAll.getY(), craftAll.getWidth(), craftAll.getHeight()));
			int y = bodyBottom + 4;
			String key = AutoCraftTutorial.treeLesson() ? "lesson.tree.confirm" : "lesson.confirm";
			for (var line : font.split(label(key), panelWidth - 22)) {
				draw.drawString(font, line, left + 11, y, 0xFFCE73);
				y += 10;
			}
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double amount) {
		scroll = Mth.clamp(scroll - (int) Math.round(amount * 24), 0, maxScroll);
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
				if (!minecraft.options.keyInventory.matches(keyCode, scanCode)) {
					return super.keyPressed(keyCode, scanCode, modifiers);
				}
				onClose();
			}
		}
		return true;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
