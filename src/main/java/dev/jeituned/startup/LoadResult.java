package dev.jeituned.startup;

import mezz.jei.library.runtime.JeiRuntime;

/**
 * What a background load hands back to the client thread: what it built ({@code core}) and the
 * runtime, registered and sent to plugins, ready to publish. A class of its own because records nested
 * in a mixin are not copied with their constructors.
 */
public record LoadResult<C>(C core, JeiRuntime runtime) {
}
