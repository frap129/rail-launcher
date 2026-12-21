package dev.maples.rail

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList

private const val EXPECTED_EXCLUDED_FONT_PATH: String = "fonts/"
private const val EXPECTED_EXCLUDED_WALLPAPER_PATH: String = "theme-wallpapers/"

class BackupRulesTest {
    @Test
    fun `legacy backup rules exclude fonts and theme wallpapers`() {
        val root: Element = parseXmlDocument(file = File("src/main/res/xml/backup_rules.xml")).documentElement

        assertEquals(
            setOf(EXPECTED_EXCLUDED_FONT_PATH, EXPECTED_EXCLUDED_WALLPAPER_PATH),
            fileExcludes(element = root)
        )
    }

    @Test
    fun `data extraction rules exclude fonts and theme wallpapers from cloud backup and device transfer`() {
        val root: Element = parseXmlDocument(file = File("src/main/res/xml/data_extraction_rules.xml")).documentElement

        assertEquals(
            setOf(EXPECTED_EXCLUDED_FONT_PATH, EXPECTED_EXCLUDED_WALLPAPER_PATH),
            fileExcludes(element = root.childElement(name = "cloud-backup"))
        )
        assertEquals(
            setOf(EXPECTED_EXCLUDED_FONT_PATH, EXPECTED_EXCLUDED_WALLPAPER_PATH),
            fileExcludes(element = root.childElement(name = "device-transfer"))
        )
    }

    private fun Element.childElement(name: String): Element {
        val children: NodeList = getElementsByTagName(name)
        return children.item(0) as Element
    }

    private fun fileExcludes(element: Element): Set<String> {
        val excludes: NodeList = element.getElementsByTagName("exclude")
        return (0 until excludes.length)
            .map { index: Int -> excludes.item(index) as Element }
            .filter { exclude: Element -> exclude.getAttribute("domain") == "file" }
            .map { exclude: Element -> exclude.getAttribute("path") }
            .toSet()
    }
}
