package skycasino.jerry.wheel;

/**
 * Conventions: the wheel angle θ (degrees) grows as the wheel turns clockwise on screen. The pointer is fixed at the
 * top, so the wheel-local angle under the pointer is {@code (-θ) mod 360} and decreases as the wheel turns.
 */
public final class SpinMath {
	private SpinMath() {
	}

	public static double wrap(double degrees) {
		double r = degrees % 360.0;
		return r < 0 ? r + 360.0 : r;
	}

	/** Wheel-local angle currently under the pointer. */
	public static double localUnderPointer(double wheelAngle) {
		return wrap(-wheelAngle);
	}

	/** Screen angle (clockwise from the top) at which a wheel-local angle is currently drawn. */
	public static double screenAngle(double localAngle, double wheelAngle) {
		return wrap(localAngle + wheelAngle);
	}
}
