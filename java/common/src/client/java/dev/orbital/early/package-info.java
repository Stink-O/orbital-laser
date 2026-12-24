/**
 * What runs before the game opens its window. On NeoForge these classes are in the outer jar alone, loaded by the loader's early
 * class loader, and the mod uses those same ones (neoforge/build.gradle): so nothing here may name the mod's other classes or
 * Minecraft's, only the JDK, LWJGL and slf4j, and no other class of the mod may be put in this package.
 */
package dev.orbital.early;
