package dev.maples.rail

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList

/** Parses the namespace-aware XML at [file] for tests that read repository XML source files. */
internal fun parseXmlDocument(file: File): Document =
    DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(file)

/** Returns the descendant elements of this element named [tagName]. */
internal fun Element.elements(tagName: String): List<Element> {
    val elements: NodeList = getElementsByTagName(tagName)
    return (0 until elements.length).map { index: Int -> elements.item(index) as Element }
}
