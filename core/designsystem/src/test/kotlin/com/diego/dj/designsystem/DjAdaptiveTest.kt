package com.diego.dj.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DjAdaptiveTest {

    /** Ventanas utiles representativas: movil pequeno, medio y grande, tablet y multi-window. */
    private val viewports = listOf(
        640f to 360f,
        740f to 360f,
        800f to 380f,
        851f to 393f,
        914f to 411f,
        1000f to 450f,
        360f to 640f,
        411f to 914f,
        1280f to 800f,
        480f to 300f,
    )

    @Test
    fun railAndTopBarAlwaysFitInsideTheWindow() {
        viewports.forEach { (width, height) ->
            listOf(0.85f, 1f, 1.3f, 2f).forEach { fontScale ->
                val spec = resolveDjLayoutSpec(width, height, fontScale)
                assertTrue("Top bar de ${spec.topBarHeightDp} en $width x $height", spec.topBarHeightDp < height)
                assertTrue("Rail de ${spec.railWidthDp} en $width x $height", spec.railWidthDp < width)
            }
        }
    }

    @Test
    fun railKeepsTheAccessibleTouchWidthEvenOnTheNarrowestWindow() {
        val spec = resolveDjLayoutSpec(widthDp = 320f, heightDp = 240f, fontScale = 1f)
        assertTrue(spec.railWidthDp >= MIN_TOUCH_TARGET_DP * 0.4f)
        assertFalse("Sin espacio no se prometen etiquetas", spec.showRailLabels)
    }

    @Test
    fun railItemsNeverDropBelowTheAccessibleTouchHeight() {
        viewports.forEach { (width, height) ->
            val spec = resolveDjLayoutSpec(width, height, 1f)
            assertTrue(spec.railItemHeightDp >= MIN_TOUCH_TARGET_DP)
        }
    }

    @Test
    fun labelsAppearOnlyWhenTheyFit() {
        assertTrue(resolveDjLayoutSpec(914f, 411f, 1f).showRailLabels)
        assertFalse(resolveDjLayoutSpec(360f, 640f, 1f).showRailLabels)
        assertFalse("Con fuente muy grande la etiqueta se retira", resolveDjLayoutSpec(914f, 411f, 1.8f).showRailLabels)
    }

    @Test
    fun scaleIsBoundedAndDrivenByTheShortSide() {
        assertEquals(1f, resolveDjScale(914f, 411f), 0.01f)
        assertEquals(1f, resolveDjScale(411f, 914f), 0.01f)
        assertTrue(resolveDjScale(320f, 240f) >= 0.78f)
        assertTrue(resolveDjScale(2000f, 1600f) <= 1.25f)
    }

    @Test
    fun sizeClassesFollowTheWindowAndNotTheDevice() {
        assertEquals(DjSizeClass.EXPANDED, resolveDjLayoutSpec(914f, 411f, 1f).widthClass)
        assertEquals(DjSizeClass.COMPACT, resolveDjLayoutSpec(914f, 411f, 1f).heightClass)
        assertEquals(DjSizeClass.COMPACT, resolveDjLayoutSpec(411f, 914f, 1f).widthClass)
        assertTrue(resolveDjLayoutSpec(411f, 914f, 1f).isLandscape.not())
    }

    @Test
    fun degenerateWindowsDoNotProduceInvalidMetrics() {
        val spec = resolveDjLayoutSpec(0f, 0f, 1f)
        assertTrue(spec.topBarHeightDp > 0f)
        assertTrue(spec.railWidthDp > 0f)
        assertTrue(spec.pagePaddingDp > 0f)
    }
}
