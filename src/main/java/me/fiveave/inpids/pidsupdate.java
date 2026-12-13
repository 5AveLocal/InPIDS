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
            String indexpath = staplat + ".locations." + pidsindex;
            String stylepath = indexpath + ".style";
            String pidsstyle = stapidslist.dataconfig.getString(stylepath);
            stylerec sr = stylemap.get(pidsstyle);
            // Get data from stylelist.yml
            int height = sr.getHeight();
            List<Integer> lines = sr.getLines();
            int loopinterval = sr.getLoopinterval();
            int flashinterval = sr.getFlashinterval();
            String pospath = getPospath(pidsindex, staplat);
            ArrayList<Location> loclist = getPidsLocFromPosPath(pospath);
            long ticks = System.currentTimeMillis() / 50;
            int signsize = loclist.size();
            int linesize = lines.size();
            for (int count = 0; count < linesize * height; count++) {
                for (int i = 0; i < signsize; i++) {
                    Location setloc = loclist.get(i);
                    List<Player> nearbyPlayers = new ArrayList<>();
                    World world = setloc.getWorld();
                    if (world != null) {
                        for (Player player : world.getPlayers()) {
                            if (player.getLocation().distanceSquared(setloc) <= 2304.0) {
                                nearbyPlayers.add(player);
                            }
                        }

                        // Stop early if nobody is around to see the signs
                        if (nearbyPlayers.isEmpty()) {
                            return;
                        }
                        // Variables
                        String onestyle = sr.getStyles().get(i);
                        // Display variables
                        int displine = lines.get(count % linesize);
                        String dispstr = null;
                        String trainname = null;
                        // Skip and set to blank if not found
                        if (count < depreclist.size()) {
                            deprec thisdeprec = depreclist.get(count);
                            trainname = thisdeprec.getName();
                            int time = thisdeprec.getTime();
                            if (trainname != null) {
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
                                    // Language selector (by current time)
                                    int langsize = destination.length;
                                    int thislang = Math.toIntExact(ticks % ((long) loopinterval * langsize) / loopinterval);
                                    // Flash selector
                                    boolean thisflash = ticks % ((long) flashinterval * 2) / flashinterval == 0;
                                    // Language split
                                    assert onestyle != null;
                                    String[] splitonelang = onestyle.split("\\|");
                                    String onelangstyle = splitonelang[Math.min(splitonelang.length - 1, thislang)];
                                    // Variable replacement
                                    int mtime = (int) (time / 60.0);
                                    boolean stop = stl.getStop().get(stl.getStaIndex(stacode));
                                    boolean atterminus = stl.getStacode().get(terminusindex).equals(stacode);
                                    String dest = destination[thislang];
                                    String trainarr = getSplitStyleMsg(sr, "trainarr")[thislang];
                                    String trainpass = getSplitStyleMsg(sr, "trainpass")[thislang];
                                    String trainstopping = getSplitStyleMsg(sr, "trainstopping")[thislang];
                                    String typepass = getSplitStyleMsg(sr, "typepass")[thislang];
                                    String terminus = getSplitStyleMsg(sr, "terminus")[thislang];
                                    String notinservice = getSplitStyleMsg(sr, "notinservice")[thislang];
                                    String min = getSplitStyleMsg(sr, "min")[thislang];
                                    //String delay = getSplitStyleMsg(sr, "delay")[thislang];
                                    // Display string replacements
                                    dispstr = onelangstyle
                                            .replace("%type_color", typecolor)
                                            .replace("%type", atterminus ? notinservice : (stop ? type[thislang] : typepass))
                                            .replace("%line_color", linecolor)
                                            .replace("%line", line[thislang])
                                            .replace("%dest", String.valueOf(!atterminus ? dest : terminus))
                                            .replace("%tmin", String.valueOf(stat.equals("drive") || !stacode.equals(location) ? (mtime + min) : stat.equals("stop") ? trainstopping : (thisflash ? (stop ? trainarr : trainpass) : "")));
                                    dispstr = colorparser.parseColors(dispstr);
                                } catch (Exception ignored) {
                                    // If anything null then display will be set to blank
                                }
                            }
                        }
                        // Set sign
                        try {
                            // Update only if sign is different from last tick (requires non-null), or train is null
                            // If dispstr is null or train has passed station then set to blank
                            String setstr = dispstr == null || getTimeToStation(trainname, stacode) == Integer.MIN_VALUE ? "" : dispstr;
                            String[] oldlines;
                            if (!signtotext.containsKey(setloc)) {
                                BlockState state = setloc.getBlock().getState();
                                oldlines = state instanceof Sign ts ? ts.getLines().clone() : new String[]{"", "", "", ""};
                            } else {
                                oldlines = signtotext.get(setloc);
                            }
                            String[] newlines = oldlines.clone();
                            newlines[displine] = setstr;
                            if (Arrays.compare(oldlines, newlines) != 0) {
                                // Only do if chunk is loaded
                                if (!world.isChunkLoaded(setloc.getBlockX() >> 4, setloc.getBlockZ() >> 4)) {
                                    return;
                                }
                                // Only send to players within 48 blocks
                                double maxDistanceSquared = 25600;
                                for (Player player : world.getPlayers()) {
                                    if (player.getLocation().distanceSquared(setloc) <= maxDistanceSquared) {
                                        player.sendSignChange(setloc, newlines);
                                    }
                                }
                                signtotext.put(setloc, newlines);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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