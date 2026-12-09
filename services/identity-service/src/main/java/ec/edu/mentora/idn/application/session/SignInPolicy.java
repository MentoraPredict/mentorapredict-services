package ec.edu.mentora.idn.application.session;

/**
 * What this installation accepts at sign-in.
 *
 * @param administratorPassword whether an administrator may sign in with a local password alone. It
 *     is a temporary exception until the second factor of MPC-84 exists.
 */
public record SignInPolicy(boolean administratorPassword) {}
