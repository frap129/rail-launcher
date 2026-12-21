package dev.maples.rail

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document

/** Parses the namespace-aware XML at [file] for tests that read source manifests and backup rules. */
internal fun parseXmlDocument(file: File): Document =
    DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(file)
