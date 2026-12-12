package cn.academy.port.city;

/** Eight compact architectural rooftop crowns, confined inside each building parapet with grounded support. */
final class CityRooftop {
    private CityRooftop() {}
    static int variant(long hash) { return (int) ((hash >>> 24) & 7); }

    /** Relative y=0 is above the roof slab; -1 is the slab itself. */
    static String block(long hash, int a, int b, int width, int depth, int y) {
        int x = a - width / 2, z = b - depth / 2, ax = Math.abs(x), az = Math.abs(z);
        return switch (variant(hash)) {
            case 0 -> { // Mechanical penthouse core
                if (ax <= 2 && az <= 1 && y >= 0 && y <= 2)
                    yield y == 2 ? "academy:dark_panel_wall" : "academy:brushed_steel";
                yield null;
            }
            case 1 -> { // Twin planter beds
                if (ax == 4 && az <= 3 && y == 0) yield "minecraft:grass_block";
                if (ax == 4 && az <= 3 && y == 1) yield "minecraft:flowering_azalea_leaves[persistent=true]";
                yield null;
            }
            case 2 -> { // Central communications spire (contract: y==5 center is neon_cyan)
                if (x == 0 && z == 0 && y >= 0 && y <= 5)
                    yield y == 5 ? "academy:neon_cyan" : "academy:pillar_white";
                yield null;
            }
            case 3 -> { // Helipad marking & corner beacons
                if (y == -1 && ((ax == 3 && az <= 3) || (az == 0 && ax <= 3))) yield "minecraft:white_concrete";
                if (y == 0 && ax == 5 && az == 5) yield "academy:neon_amber";
                yield null;
            }
            case 4 -> { // Solar photovoltaic array & inverter unit
                if (ax <= 1 && az <= 1 && y >= 0 && y <= 1) yield y == 1 ? "academy:brushed_steel" : "academy:dark_panel_wall";
                if (ax <= 5 && (az == 3 || az == 5)) {
                    if (y == 0) yield "academy:brushed_steel";
                    if (y == 1) yield "academy:dark_panel_wall";
                }
                yield null;
            }
            case 5 -> { // Twin HVAC cooling towers with aviation beacon
                boolean westTower = x >= -5 && x <= -2 && z >= -3 && z <= 0;
                boolean eastTower = x >= 2 && x <= 5 && z >= 0 && z <= 3;
                if ((westTower || eastTower) && y >= 0 && y <= 2)
                    yield y == 2 ? "academy:dark_panel_wall" : "academy:brushed_steel";
                if (x == 3 && z == 1 && y == 3) yield "academy:neon_amber";
                yield null;
            }
            case 6 -> { // Conservatory garden enclosure with glazed rim
                if (ax <= 4 && az <= 3) {
                    boolean wall = ax == 4 || az == 3;
                    if (y == 0) yield wall ? "academy:white_panel_wall" : "minecraft:grass_block";
                    if (y == 1) {
                        if (wall) yield "academy:curtain_glass_clear";
                        if (ax == 2 && az == 1) yield "minecraft:flowering_azalea_leaves[persistent=true]";
                    }
                    if (y == 2 && wall) yield "academy:white_panel_slab[type=bottom]";
                }
                yield null;
            }
            default -> { // Rooftop LED billboard frame
                if (z == 0 && ax <= 4) {
                    if (y == 0) yield "academy:brushed_steel";
                    if (y == 1 || y == 2) yield "academy:led_screen";
                    if (y == 3) yield "academy:neon_cyan";
                }
                yield null;
            }
        };
    }
}
