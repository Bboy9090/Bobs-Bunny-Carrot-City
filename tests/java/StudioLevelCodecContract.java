import com.bluephoenixstudios.bobsbunnycarrotcity.model.StudioLevelCodec;
import java.util.Arrays;

public final class StudioLevelCodecContract {
    private static int assertions = 0;
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
    private static void invalid(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException expected) {
            assertions++;
            return;
        }
        throw new AssertionError(message);
    }
    private static String[][] copy(String[][] source) {
        return Arrays.stream(source).map(String[]::clone).toArray(String[][]::new);
    }
    public static void main(String[] args) {
        String biome = "GOLDEN_WORLD_KINGDOM";
        String[][] blocks = {
            {"RAINBOW_BRIDGE", "SLY_SCOUT", "RAINBOW_CARROT"},
            {"CABLE_CAR_RAIL", "STREET_SWEEPER", "-"},
            {"BOUNCY_AWNING", "MECHA_FOX", "SPRING_KICKS"},
            {"RHYTHM_BEAT_BLOCK", "ILLUSION_PHANTOM", "-"},
            {"UPDRAFT_VENT", "WRENCH_FOX", "GOLDEN_BOBS"},
            {"RAINBOW_BRIDGE", "GOLDEN_GUARDIAN_BOSS", "WASABI_CARROT"}
        };
        String known = "CCS1.GOLDEN_WORLD_KINGDOM.RAINBOW_BRIDGE,SLY_SCOUT,RAINBOW_CARROT.CABLE_CAR_RAIL,STREET_SWEEPER,-.BOUNCY_AWNING,MECHA_FOX,SPRING_KICKS.RHYTHM_BEAT_BLOCK,ILLUSION_PHANTOM,-.UPDRAFT_VENT,WRENCH_FOX,GOLDEN_BOBS.RAINBOW_BRIDGE,GOLDEN_GUARDIAN_BOSS,WASABI_CARROT.6DC0E12A";
        String code = StudioLevelCodec.encode(biome, blocks);
        check(code.equals(known), "Python stdlib CRC32 known-answer mismatch");
        String[][] decoded = StudioLevelCodec.decode(known);
        check(decoded[0][0].equals(biome), "biome");
        check(Arrays.deepEquals(Arrays.copyOfRange(decoded, 1, 7), blocks), "all segments and items");
        check(StudioLevelCodec.encode(biome, blocks).equals(code), "canonical deterministic encoding");
        for (int index = 0; index < 6; index++) {
            for (int field = 0; field < 3; field++) {
                String[][] different = copy(blocks);
                different[index][field] = field == 0 ? "SOLID" : different[index][field].equals("-") ? "SLY_SCOUT" : "-";
                String changed = StudioLevelCodec.encode(biome, different);
                check(!code.equals(changed), "field omitted: " + index + "/" + field);
                check(Arrays.deepEquals(Arrays.copyOfRange(StudioLevelCodec.decode(changed),1,7), different), "field lost");
            }
        }
        String[] biomes = {"GOLDEN_WORLD_KINGDOM", "NEON_ROOFTOPS", "COSMIC_HARE_FORTRESS"};
        String[] platforms = {"RAINBOW_BRIDGE","CABLE_CAR_RAIL","BOUNCY_AWNING","RHYTHM_BEAT_BLOCK","UPDRAFT_VENT","SOLID"};
        String[] enemies = {"-","SLY_SCOUT","STREET_SWEEPER","MECHA_FOX","GLADIATOR_FOX","GOLDEN_GUARDIAN_BOSS","WRENCH_FOX","ILLUSION_PHANTOM"};
        String[] items = {"-","RAINBOW_CARROT","GOLDEN_BOBS","WASABI_CARROT","SWAG_SHADES","SPRING_KICKS"};
        for (String b : biomes) for (String p : platforms) for (String e : enemies) for (String i : items) {
            String[][] sample = new String[6][];
            for (int j=0;j<6;j++) sample[j]=new String[]{p,e,i};
            String[][] restored = StudioLevelCodec.decode(StudioLevelCodec.encode(b, sample));
            check(restored[0][0].equals(b) && Arrays.deepEquals(Arrays.copyOfRange(restored,1,7), sample), "palette round trip");
        }
        invalid(() -> StudioLevelCodec.decode(null), "null accepted");
        invalid(() -> StudioLevelCodec.decode(""), "empty accepted");
        invalid(() -> StudioLevelCodec.decode("GS-RAINBOW-24K"), "legacy seed accepted");
        invalid(() -> StudioLevelCodec.decode("STUDIO-GOL-001122334455"), "lossy legacy accepted");
        invalid(() -> StudioLevelCodec.decode(code.replace("CCS1","CCS2")), "unknown version accepted");
        invalid(() -> StudioLevelCodec.decode(code.replace("SLY_SCOUT","MECHA_FOX")), "damaged field accepted");
        invalid(() -> StudioLevelCodec.decode(code.substring(0, code.length()-1)), "damaged checksum accepted");
        invalid(() -> StudioLevelCodec.decode(code + ".EXTRA"), "extra field accepted");
        invalid(() -> StudioLevelCodec.decode("X".repeat(1025)), "oversize accepted");
        invalid(() -> StudioLevelCodec.decode(" " + code), "noncanonical whitespace accepted");
        invalid(() -> StudioLevelCodec.encode("-",blocks), "missing biome accepted");
        invalid(() -> StudioLevelCodec.encode(biome,Arrays.copyOf(blocks,5)), "short layout accepted");
        invalid(() -> StudioLevelCodec.encode(biome,Arrays.copyOf(blocks,7)), "long layout accepted");
        for (String bad : new String[]{"","A,B","A.B","a","💥","X".repeat(49)}) {
            String[][] sample = copy(blocks); sample[0][2] = bad;
            invalid(() -> StudioLevelCodec.encode(biome,sample), "malformed token accepted");
        }
        System.out.println(assertions + " production Studio codec assertions passed");
    }
}
