package me.fiveave.inpids;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;

import static me.fiveave.inpids.main.*;
import static me.fiveave.inpids.statimelist.getTimeToStation;

/// PIDS updating class
class pidsupdate {

    /// HashMap of text on sign
    static final HashMap<Location, String[]> signtotext = new HashMap<>();
    private static final String[] placeholders = {
            "%type_color", "%type", "%line_color", "%line", "%dest", "%tmin", "%plat"
    };

    /// Gets BlockFace relative to left of sign
    ///
    /// @param bf BlockFace of the sign
    /// @return BlockFace relative to left of sign
    static BlockFace getLeftbf(BlockFace bf) {
        // Get BlockFace relative to left of sign
        return switch (bf) {
            case EAST -> BlockFace.NORTH;
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            default -> bf;
        };
    }

    /// Splits message into different languages with specified style
    ///
    /// @param style stylerec of the PIDS display
    /// @param path  Path of item (message) to be fetched
    /// @return String array of messages in different languages
    private static String[] getSplitStyleMsg(stylerec style, String path) {
        return Objects.requireNonNull(style.getMessages().get(path)).split("\\|");
    }

    /// Updates a single PIDS display on platform
    ///
    /// @param stacode    Station code
    /// @param plat       Platform number
    /// @param depreclist Departure record list
    /// @param pidsindex  PIDS display number
    // Update single PIDS display on platform
    static void updateSinglePidsDisplay(String stacode, String plat, ArrayList<deprec> depreclist, String pidsindex) {
        try {
            String staplat = stacode + "." + plat;
            String pidsstyle = stapidslist.dataconfig.getString(staplat + ".locations." + pidsindex + ".style");
            stylerec sr = stylemap.get(pidsstyle);
            if (sr == null) return;

            int height = sr.getHeight();
            List<Integer> lines = sr.getLines();
            int loopinterval = sr.getLoopinterval();
            int flashinterval = sr.getFlashinterval();
            List<String> styles = sr.getStyles();

            String pospath = getPospath(pidsindex, staplat);
            ArrayList<Location> loclist = getPidsLocFromPosPath(pospath);
            int signsize = loclist.size();
            int linesize = lines.size();
            long ticks = System.currentTimeMillis() / 50;

            for (int count = 0; count < linesize * height; count++) {
                int displine = lines.get(count % linesize);

                // Resolve train data once per row (count) instead of repeating for every sign (i)
                String trainname;
                String[] values = null;
                int thislang = 0;

                if (count < depreclist.size()) {
                    deprec thisdeprec = depreclist.get(count);
                    trainname = thisdeprec.getName();
                    int time = thisdeprec.getTime();

                    if (trainname != null && getTimeToStation(trainname, stacode) != Integer.MIN_VALUE) {
                        try {
                            String linesys = trainlist.dataconfig.getString(trainname + ".linesys");
                            String location = trainlist.dataconfig.getString(trainname + ".location");
                            String stat = Objects.requireNonNull(trainlist.dataconfig.getString(trainname + ".stat"));
                            String[] line = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line")).split("\\|");
                            String linecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".line_color"));
                            String[] type = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type")).split("\\|");
                            String typecolor = Objects.requireNonNull(linetypelist.dataconfig.getString(linesys + ".type_color"));

                            statimelist stl = stlmap.get(linesys);
                            int terminusindex = stl.getSize() - 1;
                            String[] destination = stl.getStaname().get(terminusindex);

                            int langsize = destination.length;
                            thislang = Math.toIntExact(ticks % ((long) loopinterval * langsize) / loopinterval);
                            boolean thisflash = ticks % ((long) flashinterval * 2) / flashinterval == 0;

                            int mtime = (int) (time / 60.0);
                            boolean stop = stl.getStop().get(stl.getStaIndex(stacode));
                            boolean atterminus = stl.getStacode().get(terminusindex).equals(stacode);

                            String tmin;
                            if (stat.equals("drive") || !stacode.equals(location)) {
                                tmin = mtime + getSplitStyleMsg(sr, "min")[thislang];
                            } else if (stat.equals("stop")) {
                                tmin = getSplitStyleMsg(sr, "trainstopping")[thislang];
                            } else {
                                tmin = thisflash ? getSplitStyleMsg(sr, stop ? "trainarr" : "trainpass")[thislang] : "";
                            }

                            values = new String[]{
                                    typecolor,
                                    atterminus ? getSplitStyleMsg(sr, "notinservice")[thislang] : (stop ? type[thislang] : getSplitStyleMsg(sr, "typepass")[thislang]),
                                    linecolor,
                                    line[thislang],
                                    atterminus ? getSplitStyleMsg(sr, "terminus")[thislang] : destination[thislang],
                                    tmin,
                                    stl.getPlat().get(stl.getStaIndex(stacode))
                            };
                        } catch (Exception ignored) {
                            values = null;
                        }
                    }
                }

                // Update each sign column
                for (int i = 0; i < signsize; i++) {
                    Location setloc = loclist.get(i);
                    World world = setloc.getWorld();
                    if (world == null || !world.isChunkLoaded(setloc.getBlockX() >> 4, setloc.getBlockZ() >> 4)) {
                        continue;
                    }

                    // Collect players within 48 blocks (48^2 = 2304) once
                    List<Player> nearbyPlayers = null;
                    for (Player player : world.getPlayers()) {
                        if (player.getLocation().distanceSquared(setloc) <= 2304) {
                            if (nearbyPlayers == null) nearbyPlayers = new ArrayList<>();
                            nearbyPlayers.add(player);
                        }
                    }
                    if (nearbyPlayers == null) {
                        continue;
                    }

                    String setstr = "";
                    if (values != null) {
                        String onestyle = styles.get(i);
                        if (onestyle != null) {
                            String[] langStyles = onestyle.split("\\|");
                            String onelangstyle = langStyles[Math.min(langStyles.length - 1, thislang)];
                            setstr = colorparser.parseColors(placeholderformatter.format(onelangstyle, placeholders, values));
                        }
                    }

                    try {
                        String[] oldlines = signtotext.get(setloc);
                        if (oldlines == null) {
                            BlockState state = setloc.getBlock().getState();
                            oldlines = state instanceof Sign ts ? ts.getLines().clone() : new String[]{"", "", "", ""};
                        }

                        if (!Objects.equals(oldlines[displine], setstr)) {
                            String[] newlines = oldlines.clone();
                            newlines[displine] = setstr;
                            for (Player player : nearbyPlayers) {
                                player.sendSignChange(setloc, newlines);
                            }
                            signtotext.put(setloc, newlines);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }


    /// Updates a multi-platform PIDS display by merging departure records from selected platforms
    ///
    /// @param stacode   Station code
    /// @param platKey   Comma-separated platform numbers (e.g. "1,2,3")
    /// @param pidsindex PIDS display number
    static void updateMultiPlatPidsDisplay(String stacode, String platKey, String pidsindex) {
        ArrayList<deprec> combined = new ArrayList<>();
        for (String p : platKey.split(",")) {
            platpidssys pps = pidsrecmap.get(stacode + "." + p);
            if (pps != null) {
                combined.addAll(pps.depreclist);
            }
        }
        combined.sort(Comparator.comparingInt(deprec::getTime));
        updateSinglePidsDisplay(stacode, platKey, combined, pidsindex);
    }

    static String getPospath(String pidsindex, String staplat) {
        return staplat + ".locations." + pidsindex + ".pos";
    }

    static ArrayList<Location> getPidsLocFromPosPath(String pospath) {
        ArrayList<Location> loclist = new ArrayList<>();
        ConfigurationSection cs = Objects.requireNonNull(stapidslist.dataconfig.getConfigurationSection(pospath));
        Set<String> locset = cs.getKeys(false);
        for (String strloc : locset) {
            loclist.add(stapidslist.dataconfig.getLocation(pospath + "." + strloc));
        }
        return loclist;
    }
}