import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatActionWindow;
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CityVitality;

public final class CombatAndVitalityContract {
    private static int checks;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
    public static void main(String[] args) {
        CombatActionWindow chain = new CombatActionWindow();
        check(chain.nextLight() == 1, "fresh jab");
        check(!chain.permits(2, 0, false, true), "cannot skip jab");
        check(!chain.permits(1, 0, false, false), "ground light cannot execute airborne");
        check(!chain.permits(0, 0, true, true), "aerial strike not grounded");
        check(!chain.permits(0, Float.NaN, false, true), "nonfinite recovery rejected");
        check(chain.permits(1, 0, false, true), "jab legal at rest");
        chain.accepted(1, .14f);
        check(!chain.permits(2, .12f, false, true), "cannot cancel recovery with next light");
        check(!chain.permits(0, .12f, false, true), "heavy cannot bypass recovery");
        chain.step(.14f);
        check(chain.nextLight() == 2 && chain.permits(2, 0, false, true), "kick legal after jab recovery");
        check(!chain.permits(1, 0, false, true), "cannot reset sequence early");
        chain.accepted(2, .16f);
        chain.step(.16f);
        check(chain.nextLight() == 3 && chain.permits(3, 0, false, true), "uppercut legal after kick recovery");
        chain.accepted(3, .24f);
        chain.step(.24f);
        check(chain.nextLight() == 1, "three-stage chain loops");
        chain.accepted(1, .14f);
        chain.step(.90f);
        check(chain.nextLight() == 1 && !chain.permits(2, 0, false, true), "expired timing resets");
        chain.accepted(1, .14f);
        chain.accepted(0, .34f);
        check(chain.nextLight() == 1, "heavy breaks ground-light chain");
        chain.accepted(1, .14f);
        chain.step(Float.NaN);
        check(chain.nextLight() == 2, "invalid elapsed time cannot corrupt chain");
        chain.reset();
        check(chain.nextLight() == 1, "interrupt returns to jab");
        // Real damage helper used by the City engine.
        CityVitality hp = new CityVitality();
        check(hp.getHealth() == 100 && !hp.isDefeated(), "fresh health");
        check(hp.hit(12, 2.31f, 0f, false) == 0, "horizontal whiff");
        check(hp.hit(12, 1f, 1.36f, false) == 0, "vertical whiff");
        check(hp.hit(12, 1f, 0f, true) == 0, "dodge prevents actual damage");
        check(hp.hit(12, Float.NaN, 0f, false) == 0, "NaN distance denied");
        check(hp.hit(12, 1f, -1f, false) == 0, "invalid vertical range denied");
        check(hp.hit(-12, 1f, 0f, false) == 0, "negative damage cannot heal");
        check(hp.getHealth() == 100, "rejected damage leaves health intact");
        check(hp.hit(12, 2.3f, 1.35f, false) == 12 && hp.getHealth() == 88, "inclusive valid contact");
        check(hp.hit(12, 1f, 0f, false) == 0, "same-time contacts protected");
        hp.step(.64f);
        check(hp.hit(12, 1f, 0f, false) == 0, "grace still active");
        hp.step(.02f);
        check(hp.hit(12, 1f, 0f, false) == 12 && hp.getHealth() == 76, "contact after grace");
        hp.step(Float.NaN);
        check(hp.hit(12, 1f, 0f, false) == 0, "invalid dt cannot skip grace");
        hp.step(.66f);
        check(hp.hit(500, 1f, 0f, false) == 76 && hp.isDefeated(), "overkill clamped");
        check(hp.hit(12, 1f, 0f, false) == 0, "dead actor cannot take redundant damage");
        hp.recoverAtCheckpoint();
        check(hp.getHealth() == 100 && !hp.isDefeated(), "checkpoint restores real health");
        check(hp.hit(12, 1f, 0f, false) == 0, "respawn grace");
        hp.step(1.01f);
        check(hp.hit(12, 1f, 0f, false) == 12, "respawn grace expires");
        System.out.println("Wave 2L production-helper assertions: "+checks+" passed");
    }
}
