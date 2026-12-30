package dev.maples.rail

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

private val VALUES_XML_PATH: Regex = Regex("^(.+)/src/([^/]+)/res/values[^/]*/.*\\.xml$")
private val SKIPPED_DIRECTORY_NAMES: Set<String> = setOf("build", ".git", ".gradle", ".idea", ".kotlin")
private val TEST_ONLY_SOURCE_SET_PREFIXES: List<String> = listOf("test", "androidTest")
private val TEXT_RESOURCE_TAGS: List<String> = listOf("string", "plurals")
private val TEXT_RESOURCE_TYPES: Set<String> = TEXT_RESOURCE_TAGS.toSet()
private val EXPECTED_STRING_MODULES: Set<String> = setOf(
    ":app",
    ":core:lifecycle",
    ":core:ui",
    ":feature:launcher",
    ":feature:settings"
)
private const val ITEM_TAG: String = "item"
private const val NAME_ATTRIBUTE: String = "name"
private const val TYPE_ATTRIBUTE: String = "type"
private const val SINGLE_MODULE_COUNT: Int = 1

class StringResourcesTest {
    @Test
    fun `no string name is defined by more than one module`() {
        val inputRoot: File = findRepositoryRoot()
        val actualModulesByName: Map<ResourceName, Set<String>> = collectModulesByResourceName(root = inputRoot)
        val actualScannedModules: Set<String> = actualModulesByName.values.flatten().toSet()
        val actualDuplicates: Map<ResourceName, Set<String>> =
            actualModulesByName.filterValues { modules: Set<String> -> modules.size > SINGLE_MODULE_COUNT }
        assertTrue(
            "Expected scan to reach modules defining strings; missed ${EXPECTED_STRING_MODULES - actualScannedModules}",
            actualScannedModules.containsAll(EXPECTED_STRING_MODULES)
        )
        assertEquals(
            "String resource names defined by more than one module",
            emptyMap<ResourceName, Set<String>>(),
            actualDuplicates
        )
    }
}

private data class ResourceName(val type: String, val name: String)

private data class ModuleXmlFile(val modulePath: String, val file: File)

private fun findRepositoryRoot(): File = generateSequence(File("").absoluteFile) { directory: File -> directory.parentFile }
    .first { directory: File -> File(directory, "settings.gradle.kts").isFile }

private fun collectModulesByResourceName(root: File): Map<ResourceName, Set<String>> {
    val modulesByResourceName: MutableMap<ResourceName, MutableSet<String>> = mutableMapOf()
    collectValuesXmlFiles(root = root).forEach { source: ModuleXmlFile ->
        readTextResourceNames(file = source.file).forEach { resourceName: ResourceName ->
            modulesByResourceName.getOrPut(resourceName) { mutableSetOf() }.add(source.modulePath)
        }
    }
    return modulesByResourceName
}

private fun collectValuesXmlFiles(root: File): List<ModuleXmlFile> = root.walkTopDown()
    .onEnter { directory: File -> directory.name !in SKIPPED_DIRECTORY_NAMES }
    .filter { file: File -> file.isFile }
    .mapNotNull { file: File ->
        val relativePath: String = file.relativeTo(root).invariantSeparatorsPath
        val match: MatchResult = VALUES_XML_PATH.matchEntire(relativePath) ?: return@mapNotNull null
        val sourceSet: String = match.groupValues[2]
        if (isTestOnlySourceSet(sourceSet = sourceSet)) return@mapNotNull null
        val moduleDirectory: String = match.groupValues[1]
        ModuleXmlFile(modulePath = ":${moduleDirectory.replace('/', ':')}", file = file)
    }
    .toList()

private fun isTestOnlySourceSet(sourceSet: String): Boolean =
    TEST_ONLY_SOURCE_SET_PREFIXES.any { prefix: String -> sourceSet.startsWith(prefix) }

private fun readTextResourceNames(file: File): List<ResourceName> {
    val resources: Element = parseXmlDocument(file = file).documentElement
    val tagNames: List<ResourceName> = TEXT_RESOURCE_TAGS.flatMap { tagName: String ->
        resources.elements(tagName = tagName).map { element: Element ->
            ResourceName(type = tagName, name = element.getAttribute(NAME_ATTRIBUTE))
        }
    }
    val itemNames: List<ResourceName> = resources.elements(tagName = ITEM_TAG).mapNotNull { item: Element ->
        val type: String = item.getAttribute(TYPE_ATTRIBUTE)
        if (type !in TEXT_RESOURCE_TYPES) return@mapNotNull null
        ResourceName(type = type, name = item.getAttribute(NAME_ATTRIBUTE))
    }
    return tagNames + itemNames
}
