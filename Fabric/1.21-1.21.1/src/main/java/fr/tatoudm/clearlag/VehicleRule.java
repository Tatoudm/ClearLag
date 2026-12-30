package fr.tatoudm.clearlag;

/** Location of a rule under "vehicle-types". The minecart type is null for boats. */
record VehicleRule(String group, String minecartType, String state) {
    /** Returns null when the type has no vehicle rule. */
    static VehicleRule of(String type, boolean occupied) {
        String state = occupied ? "occupied" : "empty";
        if (isChestBoat(type)) return new VehicleRule("chest-boats", null, state);
        if (isBoat(type)) return new VehicleRule("boats", null, state);
        if (isMinecart(type) && (!occupied || type.equals("MINECART"))) return new VehicleRule("minecarts", type, state);
        return null;
    }

    private static boolean isChestBoat(String type) {
        return type.equals("CHEST_BOAT");
    }

    private static boolean isBoat(String type) {
        return type.equals("BOAT");
    }

    private static boolean isMinecart(String type) {
        return type.equals("MINECART") || type.endsWith("_MINECART");
    }
}
