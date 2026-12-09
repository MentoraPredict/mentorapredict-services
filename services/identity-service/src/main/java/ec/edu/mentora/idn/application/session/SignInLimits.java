package ec.edu.mentora.idn.application.session;

/** How many refused sign-ins one address may have within the window before it has to wait. */
public record SignInLimits(int refusalsPerAddress) {}
