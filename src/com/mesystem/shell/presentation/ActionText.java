package com.mesystem.shell;

import services.modules.ActionResult;

/** Translate only protocol fields and known answers, never arbitrary paths, locations or package names. */
final class ActionText {
    static String word(String token) {
        switch(token) {
            case "Memory": return Language.text(R.string.memory);
            case "Temperature": return Language.text(R.string.ar_temperature);
            case "Voltage": return Language.text(R.string.ar_voltage);
            case "Health": return Language.text(R.string.ar_health);
            case "Power": return Language.text(R.string.ar_power);
            case "Remaining charge": return Language.text(R.string.ar_counter);
            case "Cycles": return Language.text(R.string.ar_cycles);
            case "Technology": return Language.text(R.string.ar_technology);
            case "charging": return Language.text(R.string.ar_charging);
            case "discharging": return Language.text(R.string.ar_discharging);
            case "not-charging": return Language.text(R.string.ar_not_charging);
            case "full": return Language.text(R.string.ar_full);
            case "unknown": return Language.text(R.string.ar_unknown);
            case "good": return Language.text(R.string.ar_good);
            case "overheat": return Language.text(R.string.ar_overheat);
            case "dead": return Language.text(R.string.ar_dead);
            case "over-voltage": return Language.text(R.string.ar_over_voltage);
            case "failure": return Language.text(R.string.ar_failure);
            case "cold": return Language.text(R.string.ar_cold);
            case "battery": return Language.text(R.string.ar_battery_source);
            case "AC": return Language.text(R.string.ar_ac);
            case "Wireless": return Language.text(R.string.ar_wireless);
            case "Installed": return Language.text(R.string.ar_installed);
            case "System": return Language.text(R.string.ar_system);
            case "Disabled": return Language.text(R.string.ar_disabled);
            case "Freed": return Language.text(R.string.ar_freed);
            case "Heads": return Language.text(R.string.ar_heads);
            case "Tails": return Language.text(R.string.ar_tails);
            case "It is certain": return Language.text(R.string.ar_it_is_certain);
            case "Without a doubt": return Language.text(R.string.ar_without_a_doubt);
            case "Yes, definitely": return Language.text(R.string.ar_yes_definitely);
            case "Most likely": return Language.text(R.string.ar_most_likely);
            case "Outlook good": return Language.text(R.string.ar_outlook_good);
            case "Signs point to yes": return Language.text(R.string.ar_signs_point_to_yes);
            case "Ask again later": return Language.text(R.string.ar_ask_again_later);
            case "Cannot predict now": return Language.text(R.string.ar_cannot_predict_now);
            case "Concentrate and ask again": return Language.text(R.string.ar_concentrate_and_ask_again);
            case "Better not tell you now": return Language.text(R.string.ar_better_not_tell_you_now);
            case "Do not count on it": return Language.text(R.string.ar_do_not_count_on_it);
            case "My reply is no": return Language.text(R.string.ar_my_reply_is_no);
            case "Very doubtful": return Language.text(R.string.ar_very_doubtful);
            case "Outlook not so good": return Language.text(R.string.ar_outlook_not_so_good);
            case "Dark": return Language.text(R.string.ar_dark);
            case "Light": return Language.text(R.string.ar_light);
            case "Automatic": return Language.text(R.string.ar_automatic);
            case "Custom": return Language.text(R.string.ar_custom);
            case "OS": return Language.text(R.string.ar_os);
            case "Host": return Language.text(R.string.ar_host);
            case "Kernel": return Language.text(R.string.ar_kernel);
            case "Uptime": return Language.text(R.string.ar_uptime);
            case "Display": return Language.text(R.string.ar_display);
            case "Swap": return Language.text(R.string.ar_swap);
            case "Disk": return Language.text(R.string.ar_disk);
            case "Battery": return Language.text(R.string.ar_battery);
            case "Average": return Language.text(R.string.ar_average);
            case "Loss": return Language.text(R.string.ar_loss);
            case "Saved": return Language.text(R.string.ar_saved);
            case "Folder": return Language.text(R.string.ar_folder);
            case "Patch": return Language.text(R.string.ar_patch);
            case "Load": return Language.text(R.string.ar_load);
            case "Free": return Language.text(R.string.ar_free);
            case "Total": return Language.text(R.string.ar_total);
            case "Used": return Language.text(R.string.ar_used);
            case "Weather": return Language.text(R.string.ar_weather);
            case "Feels": return Language.text(R.string.ar_feels);
            case "Wind": return Language.text(R.string.ar_wind);
            case "Humidity": return Language.text(R.string.ar_humidity);
            case "Precipitation": return Language.text(R.string.ar_precipitation);
            case "Pressure": return Language.text(R.string.ar_pressure);
            case "UV index": return Language.text(R.string.ar_uv_index);
            case "Sunrise": return Language.text(R.string.ar_sunrise);
            case "Sunset": return Language.text(R.string.ar_sunset);
            default: return token;
        }
    }
    // Only convert protocol measurements. A filename, package, network address or other free text is never rewritten.
    private static final java.util.regex.Pattern MEASUREMENT=java.util.regex.Pattern.compile(
        "([0-9]+(?:[.][0-9]+)?)( *)(Mbit/s|km/h|mAh|hPa|[TKMG]?B|ms|mm|s|h|V|°C|%)(?![a-zA-Z])");
    private static String unit(String token) {
        switch(token) {
            case "TB": return Language.text(R.string.ar_unit_tb);
            case "GB": return Language.text(R.string.ar_unit_gb);
            case "MB": return Language.text(R.string.ar_unit_mb);
            case "KB": return Language.text(R.string.ar_unit_kb);
            case "B": return Language.text(R.string.ar_unit_byte);
            case "V": return Language.text(R.string.ar_unit_v);
            case "mAh": return Language.text(R.string.ar_unit_mah);
            case "s": return Language.text(R.string.ar_unit_s);
            case "ms": return Language.text(R.string.ar_unit_ms);
            case "h": return Language.text(R.string.ar_unit_h);
            case "Mbit/s": return Language.text(R.string.ar_unit_mbps);
            case "km/h": return Language.text(R.string.ar_unit_kmh);
            case "mm": return Language.text(R.string.ar_unit_mm);
            case "hPa": return Language.text(R.string.ar_unit_hpa);
            default: return token;
        }
    }
    private static String measures(String value) {
        java.util.regex.Matcher m=MEASUREMENT.matcher(value);
        StringBuffer out=new StringBuffer();
        while(m.find()) {
            String n=m.group(1).replace('.',java.text.DecimalFormatSymbols.getInstance(Language.locale()).getDecimalSeparator());
            m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(n+m.group(2)+unit(m.group(3))));
        }
        return m.appendTail(out).toString();
    }
    static String value(ActionResult r,ActionResult.Row row) {
        switch(r.scene) {
            case BATTERY:
                if(row.label.equals("Health") || row.label.equals("Power")) return word(row.value);
                if(row.label.equals("Technology")) return row.value;
                return measures(row.value);
            case DISK: case HEAT: case LOAD: case FOLDER: case PING: case SKY: return measures(row.value);
            default: return row.value;
        }
    }
    static String headline(ActionResult r) {
        switch(r.scene) {
            case BALL: case COIN: case DAY: case NIGHT: case AUTO: case PHOTO: case VIDEO: return word(r.headline);
            case CLOCK: return r.headline.replaceAll("days?,?",Language.text(R.string.ar_day)).replaceAll("mins?",Language.text(R.string.ar_min));
            case DISK: case SPEED: case CLEAN: case PING: case SKY: return measures(r.headline);
            case MOON: return format(R.string.ar_moon,r.note);
            default: return r.headline;
        }
    }
    static String note(ActionResult r) {
        switch(r.scene) {
            case MOON: return "";
            case SIGNAL: case SPEED: return measures(r.note);
            case KEY: return format(R.string.ar_length,r.note);
            case APPS: case CLEAN: case BATTERY: case PING: case DISK: return word(r.note);
            case LOAD: case FOLDER: return Language.text(R.string.ar_scale);
            default: return r.note;
        }
    }
    static String format(int id,Object... args) { return String.format(Language.locale(),Language.text(id),args); }
}
