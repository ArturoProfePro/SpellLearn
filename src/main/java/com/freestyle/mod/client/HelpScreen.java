package com.freestyle.mod.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class HelpScreen extends Screen {
  private static final int GOLD = 16766554;
  private static final int TEXT = 13159642;
  private static final int LINE = 10;
  private static final String RU =
      "# Судья-нейросеть\nБаттл оценивает нейросеть, и ей нужен ключ API. Вставь ключ в «Настройках» на старте мира и нажми «Проверить» — игра скажет, работает ли он. Ключи задаёт хозяин мира. Позже настройки открывает команда /fri api.\n\n# Ключ Gemini\nБесплатный ключ берётся на aistudio.google.com/apikey. С ним работают оба судьи. Gemini слушает сам голос: слышит и слова, и подачу.\nТочный судья — самая честная оценка баттла. Он работает только с ключом Gemini, а на бесплатном ключе часто упирается в лимит — надёжнее платный.\n\n# Ключ Groq\nБесплатный ключ Gemini не работает? Создай аккаунт на groq.com, возьми ключ на console.groq.com/keys и вставь его в строку «Ключ Groq».\nGroq работает только в режиме «Быстрый судья» и голос не слушает: запись сначала превращается в текст. Интонацию он не оценит, а распознавание речи может ошибаться в словах.\nУ ключа есть лимит. Если судья перестал отвечать — подожди, пока лимит сбросится.\n\n# Свой API\nЛюбой сервис с API формата chat completions, например OpenRouter: адрес https://openrouter.ai/api/v1, модель и ключ. Модель должна принимать аудио. Работает как быстрый судья.\n\n# Прокси\nНейросеть недоступна в твоей стране? Впиши HTTP-прокси: хост:порт или логин:пароль@хост:порт. Если включён VPN-клиент — впиши 127.0.0.1 и его порт.\n\n# Премиум\nКлюч от автора мода для стримеров и ютуберов: судья работает сразу, без своих ключей, VPN и прокси. Ещё бывают временные ключи: автор кидает их в чат, и они работают только с быстрым судьёй.\n\n# Микрофон\nКнопка «Микрофон» на старте мира или команда /voice.\n\n# Слова\n/fri words easy — лёгкие слова\n/fri words normal — обычные\n/fri words — какие сейчас\nВ новом мире слова обычные. Менять их может хозяин мира или оператор.\n\n# Что выбрать\nСамый лучший вариант — точный судья на платном ключе Gemini.\nМы не можем повлиять на работоспособность любых API и на качество оценки всех API, кроме платного API Gemini.";
  private final Screen parent;
  private final List<HelpScreen.Row> rows = new ArrayList<>();
  private Language builtFor;
  private int builtWidth;
  private int top;
  private int w;
  private int viewH;
  private double scroll;

  HelpScreen(Screen parent) {
    super(Component.translatableWithFallback("freestyle.help.title", "Помощь"));
    this.parent = parent;
  }

  protected void init() {
    this.top = 8;
    this.w = Math.max(240, Math.min(520, this.width - 60));
    this.viewH = Math.max(40, this.height - this.top - 66);
    this.builtFor = null;
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 60,
            this.height - 28,
            120,
            20,
            Component.translatableWithFallback("freestyle.help.back", "Назад"),
            b -> this.onClose(),
            () -> true));
  }

  private void build() {
    Language lang = Language.getInstance();
    if (lang != this.builtFor || this.builtWidth != this.w) {
      this.builtFor = lang;
      this.builtWidth = this.w;
      this.rows.clear();
      String text =
          Component.translatableWithFallback(
                  "freestyle.help.text",
                  "# Судья-нейросеть\nБаттл оценивает нейросеть, и ей нужен ключ API. Вставь ключ в «Настройках» на старте мира и нажми «Проверить» — игра скажет, работает ли он. Ключи задаёт хозяин мира. Позже настройки открывает команда /fri api.\n\n# Ключ Gemini\nБесплатный ключ берётся на aistudio.google.com/apikey. С ним работают оба судьи. Gemini слушает сам голос: слышит и слова, и подачу.\nТочный судья — самая честная оценка баттла. Он работает только с ключом Gemini, а на бесплатном ключе часто упирается в лимит — надёжнее платный.\n\n# Ключ Groq\nБесплатный ключ Gemini не работает? Создай аккаунт на groq.com, возьми ключ на console.groq.com/keys и вставь его в строку «Ключ Groq».\nGroq работает только в режиме «Быстрый судья» и голос не слушает: запись сначала превращается в текст. Интонацию он не оценит, а распознавание речи может ошибаться в словах.\nУ ключа есть лимит. Если судья перестал отвечать — подожди, пока лимит сбросится.\n\n# Свой API\nЛюбой сервис с API формата chat completions, например OpenRouter: адрес https://openrouter.ai/api/v1, модель и ключ. Модель должна принимать аудио. Работает как быстрый судья.\n\n# Прокси\nНейросеть недоступна в твоей стране? Впиши HTTP-прокси: хост:порт или логин:пароль@хост:порт. Если включён VPN-клиент — впиши 127.0.0.1 и его порт.\n\n# Премиум\nКлюч от автора мода для стримеров и ютуберов: судья работает сразу, без своих ключей, VPN и прокси. Ещё бывают временные ключи: автор кидает их в чат, и они работают только с быстрым судьёй.\n\n# Микрофон\nКнопка «Микрофон» на старте мира или команда /voice.\n\n# Слова\n/fri words easy — лёгкие слова\n/fri words normal — обычные\n/fri words — какие сейчас\nВ новом мире слова обычные. Менять их может хозяин мира или оператор.\n\n# Что выбрать\nСамый лучший вариант — точный судья на платном ключе Gemini.\nМы не можем повлиять на работоспособность любых API и на качество оценки всех API, кроме платного API Gemini.")
              .getString();

      for (String par : text.split("\n", -1)) {
        String s = par.strip();
        if (s.isEmpty()) {
          this.rows.add(new HelpScreen.Row(FormattedCharSequence.EMPTY, false));
        } else {
          boolean head = s.startsWith("# ");

          for (FormattedCharSequence line :
              this.font.split(Component.literal(head ? s.substring(2) : s), this.w)) {
            this.rows.add(new HelpScreen.Row(line, head));
          }
        }
      }
    }
  }

  private int maxScroll() {
    return Math.max(0, this.rows.size() * 10 - this.viewH);
  }

  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Mth.clamp(this.scroll - delta * 10.0 * 3.0, 0.0, this.maxScroll());
    return true;
  }

  public boolean keyPressed(int key, int scan, int mods) {
    int step =
        key == 264
            ? 20
            : (key == 265
                ? -20
                : (key == 267 ? this.viewH - 10 : (key == 266 ? -(this.viewH - 10) : 0)));
    if (key != 268 && key != 269) {
      if (step != 0) {
        this.scroll = Mth.clamp(this.scroll + step, 0.0, this.maxScroll());
        return true;
      } else {
        return super.keyPressed(key, scan, mods);
      }
    } else {
      this.scroll = key == 268 ? 0.0 : this.maxScroll();
      return true;
    }
  }

  public void onClose() {
    this.minecraft.setScreen(this.parent);
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, -536212976);
    this.build();
    this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
    int cx = this.width / 2;
    int left = cx - this.w / 2;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(1.5F, 1.5F, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, 16766554, true);
    g.pose().popPose();
    int y0 = this.top + 26;
    g.fill(left - 12, y0 - 8, left + this.w + 12, y0 + this.viewH + 8, -233828328);
    g.renderOutline(left - 12, y0 - 8, this.w + 24, this.viewH + 16, -12828584);
    g.enableScissor(left - 12, y0, left + this.w + 12, y0 + this.viewH);
    int y = y0 - (int) this.scroll;

    for (HelpScreen.Row r : this.rows) {
      if (y > y0 - 10 && y < y0 + this.viewH) {
        g.drawString(this.font, r.text(), left, y, r.head() ? 16766554 : 13159642, r.head());
      }

      y += 10;
    }

    g.disableScissor();
    int max = this.maxScroll();
    if (max > 0) {
      int bar = Math.max(12, this.viewH * this.viewH / (this.rows.size() * 10));
      int by = y0 + (int) ((this.viewH - bar) * this.scroll / max);
      g.fill(left + this.w + 6, y0, left + this.w + 8, y0 + this.viewH, -14934486);
      g.fill(left + this.w + 6, by, left + this.w + 8, by + bar, -9801584);
    }

    super.render(g, mouseX, mouseY, partialTick);
  }

  private record Row(FormattedCharSequence text, boolean head) {}
}
