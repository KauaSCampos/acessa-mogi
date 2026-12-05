package com.acessamogi.app

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class LauncherManifestTest {
    private val root=if(File("src/main/AndroidManifest.xml").exists()) File(".") else File("app")
    private val android="http://schemas.android.com/apk/res/android"
    private fun activities(file: File): List<Element> {
        val factory=DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware=true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
        }
        val nodes=factory.newDocumentBuilder().parse(file).getElementsByTagName("activity")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }
    private fun isLauncher(activity: Element): Boolean {
        val filters=activity.getElementsByTagName("intent-filter")
        return (0 until filters.length).any { i ->
            val filter=filters.item(i) as Element
            fun has(tag: String,value: String): Boolean {
                val nodes=filter.getElementsByTagName(tag)
                return (0 until nodes.length).any { (nodes.item(it) as Element).getAttributeNS(android,"name")==value }
            }
            has("action","android.intent.action.MAIN") && has("category","android.intent.category.LAUNCHER")
        }
    }
    @Test fun sourceManifestsHaveExactlyOneLauncherAndKeepTheExplicitDiagnostic() {
        val all=activities(File(root,"src/main/AndroidManifest.xml"))+activities(File(root,"src/debug/AndroidManifest.xml"))
        assertEquals(listOf(".MainActivity"),all.filter(::isLauncher).map { it.getAttributeNS(android,"name") })
        assertTrue(all.any { it.getAttributeNS(android,"name")==".AuthTestActivity" })
    }
    @Test fun mergedDebugManifestLaunchesOnlyMainActivity() {
        val manifest=File(root,"build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml")
        assertTrue("Merged manifest must be generated before the JVM test",manifest.isFile)
        assertEquals(listOf("com.acessamogi.app.MainActivity"),activities(manifest).filter(::isLauncher).map { it.getAttributeNS(android,"name") })
    }
    @Test fun authenticationCallbacksAreRestrictedToExpectedPaths() {
        val main=activities(File(root,"src/main/AndroidManifest.xml")).single { it.getAttributeNS(android,"name")==".MainActivity" }
        assertEquals("singleTop",main.getAttributeNS(android,"launchMode"))
        val data=main.getElementsByTagName("data")
        assertEquals(2,data.length)
        val paths=(0 until data.length).map {
            val element=data.item(it) as Element
            assertEquals("com.acessamogi.app",element.getAttributeNS(android,"scheme"))
            assertEquals("auth",element.getAttributeNS(android,"host"))
            element.getAttributeNS(android,"path")
        }
        assertEquals(setOf("/confirm","/recovery"),paths.toSet())
    }
}
