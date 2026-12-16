/**
 * The text and checks behind the client's safe mode (client/SafeMode, client/ShaderProc, client/GlPrograms), kept free of the game
 * so the unit tests run them (`SafeTest`): the session marker that says what risky work the game had under way if it ended badly
 * (`Marker`), a program binary's file checked before a driver is handed it (`ProgramFile`), and whether the machine has the memory
 * for one more shader compile now (`Room`, `-Dorbital.memguard`). The port's own: Horizon builds its passes ahead of time.
 */
package dev.orbital.safe;
