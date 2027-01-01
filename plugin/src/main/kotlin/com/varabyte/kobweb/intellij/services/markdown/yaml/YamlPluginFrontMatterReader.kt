package com.varabyte.kobweb.intellij.services.markdown.yaml

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFileFactory
import com.varabyte.kobweb.intellij.services.markdown.FrontMatterReader
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import org.jetbrains.yaml.YAMLFileType
import org.jetbrains.yaml.YAMLUtil
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLSequence

/**
 * Reads front matter using IntelliJ's YAML plugin.
 */
internal class YamlPluginFrontMatterReader : FrontMatterReader {
    override fun read(project: Project, yaml: String): FrontMatter {
        val yamlFile = PsiFileFactory.getInstance(project)
            .createFileFromText("front-matter.yaml", YAMLFileType.YML, yaml) as YAMLFile

        fun findValue(key: FrontMatterKey) = YAMLUtil.getQualifiedKeyInFile(yamlFile, key.text)?.value
        fun findString(key: FrontMatterKey) = (findValue(key) as? YAMLScalar)?.textValue
        fun findStrings(key: FrontMatterKey) =
            (findValue(key) as? YAMLSequence)?.items.orEmpty().mapNotNull { (it.value as? YAMLScalar)?.textValue }
        return FrontMatter(
            routeOverride = findString(FrontMatterKey.ROUTE_OVERRIDE),
            funName = findString(FrontMatterKey.FUN_NAME),
            imports = findStrings(FrontMatterKey.IMPORTS),
        )
    }
}
