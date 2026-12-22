package me.fiveave.inpids;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.checkerframework.checker.nullness.qual.NonNull;

import java.util.*;

import static me.fiveave.inpids.main.*;

/// inpidscarpa sign class
class carpasign extends SignAction {

    private static final Map<String, BaseComponent[]> transferComponentCache = new HashMap<>();

    static void reloadTransferCache() {
        transferComponentCache.clear();
        for (String suffix : translist.dataconfig.getKeys(false)) {
            String mainText = colorparser.parseColors(translist.dataconfig.getString(suffix + ".text"));
            if (mainText == null) continue;

            BaseComponent[] comps = TextComponent.fromLegacyText(mainText);
            String hoverRaw = translist.dataconfig.getString(suffix + ".hover");
            if (hoverRaw != null) {
                BaseComponent[] hoverComps = TextComponent.fromLegacyText(colorparser.parseColors(hoverRaw));
                HoverEvent hoverEvent = new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hoverComps));
                for (BaseComponent c : comps) {
                    c.setHoverEvent(hoverEvent);
                }
            }
            transferComponentCache.put("%trans_" + suffix, comps);
        }
    }


    @NonNull
    TextComponent getCarPaPlaceholderReplacedString(statimelist stl, String linesys, String location, String style) {
        int thisstaindex = stl.getStaIndex(location);
        List<String> stylelines = pastylelist.dataconfig.getStringList(style + ".text");

        String[] line = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line")).split("\\|");
        String linecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line_color"));
        String[] type = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type")).split("\\|");
        String typecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type_color"));
        String orilinecode = linetypelist.dataconfig.getString(linesys + ".ori_line_code");
        String altlinecode = linetypelist.dataconfig.getString(linesys + ".alt_line_code");
        String doordir = pastylelist.dataconfig.getString(style + ".doordir." + stl.getDoorDir().get(thisstaindex));

        ArrayList<String[]> staname = stl.getStaname();
        ArrayList<String> stacode = stl.getStacode();
        ArrayList<String> transfers = stl.getTransfers();
        int stlsize = stl.getSize();
        String[] dest = staname.get(stlsize - 1);

        // Pre-build static line/type/dest placeholders once per method call
        Map<String, String> baseVars = new HashMap<>();
        for (int l = 0; l < dest.length; l++) baseVars.put("%dest_" + l, dest[l]);
        for (int l = 0; l < line.length; l++) baseVars.put("%line_" + l, line[l]);
        for (int l = 0; l < type.length; l++) baseVars.put("%type_" + l, type[l]);
        baseVars.put("%dest", String.join(" ", dest));
        baseVars.put("%line_color", linecolor);
        baseVars.put("%type_color", typecolor);
        baseVars.put("%line", String.join(" ", line));
        baseVars.put("%type", String.join(" ", type));
        if (doordir != null) baseVars.put("%door_dir", doordir);

        // Find starting station index
        int i = 0;
        outer:
        for (int selindex = -thisstaindex; selindex < stlsize - thisstaindex; selindex++) {
            String target = "%sta_" + selindex;
            for (String s : stylelines) {
                if (s.contains(target)) {
                    i = selindex + thisstaindex;
                    break outer;
                }
            }
        }

        TextComponent tc = new TextComponent();

        for (String s : stylelines) {
            boolean hasSta = s.contains("%sta_");
            boolean hasTrans = s.contains("%trans_");

            if (i >= stlsize && (hasSta || hasTrans || s.contains("%line_color"))) {
                continue;
            }

            // Copy base map and add only current station's variables
            Map<String, String> lineVars = new HashMap<>(baseVars);
            if (i < stlsize) {
                int selindex = i - thisstaindex;
                String[] curStaNames = staname.get(i);
                for (int l = 0; l < curStaNames.length; l++) {
                    lineVars.put("%sta_" + selindex + "_" + l, curStaNames[l]);
                }
                String thisstacode = stacode.get(i);
                if (orilinecode != null && altlinecode != null) {
                    thisstacode = thisstacode.replace(orilinecode, altlinecode);
                }
                lineVars.put("%sta_code_" + selindex, thisstacode);
                lineVars.put("%sta_" + selindex, String.join(" ", curStaNames));
                lineVars.put("%trans_" + selindex, String.join(" ", transfers.get(i)));
            }

            // Single-pass text replacement + color parsing
            // 1. Replace %placeholders and evaluate $apply_spacing(...)
            String formatted = placeholderformatter.format(s, lineVars);

            // 2. Apply color codes outside the spacing function
            String parsedText = colorparser.parseColors(formatted);

            BaseComponent[] components = TextComponent.fromLegacyText(parsedText);

            // Inject cached hoverable transfer components only if %trans_ remains
            if (parsedText.contains("%trans_")) {
                for (BaseComponent bc : components) {
                    if (bc instanceof TextComponent textComp && textComp.getText().contains("%trans_")) {
                        tc.addExtra(injectTransferComponents(textComp));
                    } else {
                        tc.addExtra(bc);
                    }
                }
            } else {
                for (BaseComponent bc : components) {
                    tc.addExtra(bc);
                }
            }

            tc.addExtra("\n");
            if (hasTrans) {
                i++;
            }
        }
        return tc;
    }

    private TextComponent injectTransferComponents(TextComponent source) {
        String text = source.getText();
        ComponentBuilder builder = new ComponentBuilder("");
        int pos = 0;

        while (pos < text.length()) {
            int pct = text.indexOf('%', pos);
            if (pct == -1) {
                TextComponent tail = new TextComponent(text.substring(pos));
                tail.copyFormatting(source);
                builder.append(tail, ComponentBuilder.FormatRetention.NONE);
                break;
            }

            // Find longest matching cached transfer placeholder at pct
            String matchedKey = null;
            BaseComponent[] matchedComps = null;
            for (Map.Entry<String, BaseComponent[]> entry : transferComponentCache.entrySet()) {
                String key = entry.getKey();
                if (text.startsWith(key, pct) && (matchedKey == null || key.length() > matchedKey.length())) {
                    matchedKey = key;
                    matchedComps = entry.getValue();
                }
            }

            if (matchedKey != null) {
                if (pct > pos) {
                    TextComponent before = new TextComponent(text.substring(pos, pct));
                    before.copyFormatting(source);
                    builder.append(before, ComponentBuilder.FormatRetention.NONE);
                }
                builder.append(matchedComps, ComponentBuilder.FormatRetention.NONE);
                pos = pct + matchedKey.length();
            } else {
                // Advance past '%' if not a valid transfer tag
                int nextPct = text.indexOf('%', pct + 1);
                int end = (nextPct == -1) ? text.length() : nextPct;
                TextComponent chunk = new TextComponent(text.substring(pos, end));
                chunk.copyFormatting(source);
                builder.append(chunk, ComponentBuilder.FormatRetention.NONE);
                pos = end;
            }
        }

        return new TextComponent(builder.create());
    }


    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("inpidscarpa");
    }

    @Override
    public void execute(SignActionEvent cartevent) {
        if (cartevent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartevent.hasRailedMember() && cartevent.isPowered()) {
            // Train info
            MinecartGroup mg = cartevent.getGroup();
            // Get sign info
            String linesys = cartevent.getLine(2); // linesys includes both line name and train type
            String[] l3 = cartevent.getLine(3).split(" ");
            String location = l3[0]; // Location: station on linesys
            String style = l3[1]; // PA text style (separate file for every status)
            // Getters
            statimelist stl = stlmap.get(linesys);
            if (stl == null) {
                errorLog(new Exception(linesys + ".csv does not exist!"));
                return;
            }
            // Run for each cart, get passengers to play PA
            mg.forEach(m -> inCarPaSystem(m, stl, linesys, location, style));
        }
    }

    private void inCarPaSystem(MinecartMember<?> m, statimelist stl, String linesys, String location, String style) {
        TextComponent tc = getCarPaPlaceholderReplacedString(stl, linesys, location, style);
        // Play announcement to passengers
        for (Entity e : m.getEntity().getPassengers()) {
            if (e instanceof Player p) {
                p.spigot().sendMessage(tc);
            }
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        try {
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "In-car Passenger Announcer");
            opt.setDescription("Play announcements based off statimelist");
            return opt.handle(e.getPlayer());
        } catch (Exception exception) {
            e.getPlayer().sendMessage(ChatColor.RED + "Invalid arguments!");
            e.setCancelled(true);
        }
        return true;
    }
}