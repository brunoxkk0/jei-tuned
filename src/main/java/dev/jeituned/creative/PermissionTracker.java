package dev.jeituned.creative;

import net.minecraft.world.item.CreativeModeTab;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Records which creative tabs read {@code ItemDisplayParameters.hasPermissions()} while they build. A tab
 * that never reads it builds the same contents with or without operator permissions.
 */
public final class PermissionTracker {
	private static final Set<CreativeModeTab> READ_PERMISSIONS = Collections.newSetFromMap(new IdentityHashMap<>());
	private static boolean recording;
	private static boolean read;
	private static CreativeModeTab.ItemDisplayParameters recordedFor;

	private PermissionTracker() {
	}

	public static void start() {
		READ_PERMISSIONS.clear();
		recordedFor = null;
		recording = true;
	}

	public static void stop(CreativeModeTab.ItemDisplayParameters builtWith) {
		recording = false;
		recordedFor = builtWith;
	}

	/** Whether the tab contents built with these parameters were recorded. */
	public static boolean recorded(CreativeModeTab.ItemDisplayParameters parameters) {
		return parameters != null && parameters == recordedFor;
	}

	public static boolean readPermissions(CreativeModeTab tab) {
		return READ_PERMISSIONS.contains(tab);
	}

	public static void beforeBuild() {
		read = false;
	}

	public static void afterBuild(CreativeModeTab tab) {
		if (recording && read) {
			READ_PERMISSIONS.add(tab);
		}
	}

	public static void permissionsRead() {
		if (recording) {
			read = true;
		}
	}
}
