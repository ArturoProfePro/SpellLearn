package com.spelllearn.mod.battle;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

public final class JudgeFail {
  private static final Pattern HTTP = Pattern.compile("HTTP (\\d{3})");

  private JudgeFail() {}

  public static Component reason(String raw) {
    String msg = raw == null ? "" : raw.strip();
    Matcher m = HTTP.matcher(msg);
    int code = m.find() ? Integer.parseInt(m.group(1)) : 0;
    String low = msg.toLowerCase(Locale.ROOT);
    if (low.contains("premium key") && low.contains("limit")) {
      return Component.translatableWithFallback(
          "spelllearn.fail.premium_limit", "у премиум-ключа кончились баттлы на сегодня");
    }

    if (low.contains("premium key is disabled")) {
      return Component.translatableWithFallback(
          "spelllearn.fail.premium_off", "премиум-ключ выключен автором мода");
    }

    if (low.contains("premium key has expired")) {
      return Component.translatableWithFallback(
          "spelllearn.fail.premium_expired", "срок премиум-ключа закончился");
    }

    if (low.contains("premium key")) {
      return Component.translatableWithFallback(
          "spelllearn.api.bad_premium",
          "премиум-ключ не подходит — открой «Премиум» и проверь его");
    }

    if (low.contains("too many requests at once")) {
      return Component.translatableWithFallback(
          "spelllearn.fail.busy", "по этому ключу сейчас слишком много баттлов сразу");
    }

    if (low.contains("too many wrong keys")) {
      return Component.translatableWithFallback(
          "spelllearn.fail.blocked", "слишком много неверных ключей подряд — подожди десять минут");
    }

    if (!low.contains("premium judge") && !low.contains("ai did not answer")) {
      if (!low.contains("location is not supported")
          && (code != 403 || !low.contains("not json"))) {
        if (code != 0
            || !low.contains("connect")
                && !low.contains("ssl")
                && !low.contains("ioexception")
                && !low.contains("closed")) {
          if (code >= 400 && code < 500 && low.contains("audio")) {
            return Component.translatableWithFallback(
                "spelllearn.api.no_audio", "модель не принимает аудио");
          }

          if (code != 401 && code != 403 && (code != 400 || !low.contains("api key"))) {
            if (code == 404) {
              return Component.translatableWithFallback(
                  "spelllearn.api.bad_model", "нет такой модели");
            } else if (code == 429) {
              return Component.translatableWithFallback(
                  "spelllearn.api.limit", "лимит запросов исчерпан");
            } else if (low.contains("timeout")) {
              return Component.translatableWithFallback(
                  "spelllearn.api.timeout", "не ответил вовремя");
            } else if (code >= 500) {
              return Component.translatableWithFallback(
                  "spelllearn.fail.server", "у нейросети сбой на её стороне — попробуй позже");
            } else if (low.startsWith("blocked")) {
              return Component.translatableWithFallback(
                  "spelllearn.fail.filter", "нейросеть отказалась отвечать — сработал её фильтр");
            } else if (low.contains("no candidates")
                || low.contains("no text")
                || low.contains("not json")) {
              return Component.translatableWithFallback(
                  "spelllearn.fail.empty", "нейросеть прислала пустой ответ");
            } else {
              return !msg.isEmpty() && !msg.equals("?") && !msg.equals("null")
                  ? Component.literal(msg.length() > 70 ? msg.substring(0, 70) + "…" : msg)
                  : Component.translatableWithFallback("spelllearn.fail.unknown", "неизвестна");
            }
          } else {
            return Component.translatableWithFallback("spelllearn.api.bad_key", "ключ не подходит");
          }
        } else {
          return Component.translatableWithFallback(
              "spelllearn.api.no_link", "нет связи — проверь адрес, VPN или прокси");
        }
      } else {
        return Component.translatableWithFallback(
            "spelllearn.api.region", "недоступен в твоей стране — нужен VPN или прокси");
      }
    } else {
      return Component.translatableWithFallback(
          "spelllearn.api.premium_down", "судья VKM сейчас не отвечает — попробуй позже");
    }
  }
}
