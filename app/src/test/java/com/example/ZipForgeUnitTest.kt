package com.example

import com.example.data.model.BuildVariant
import com.example.data.zip.WorkflowGenerator
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipForgeUnitTest {

    @Test
    fun workflowGenerator_includesGradleFallbackAndKeystoreGuard() {
        val yaml = WorkflowGenerator.generateWorkflowYaml("main", BuildVariant.DEBUG)
        assertTrue(yaml.contains("assembleDebug"))
        assertTrue(yaml.contains("gradle/actions/setup-gradle@v4"))
        assertTrue(yaml.contains("keytool -genkeypair"))
        assertTrue(yaml.contains("actions/upload-artifact@v4"))
    }

    @Test
    fun workflowGenerator_supportsReleaseVariant() {
        val yaml = WorkflowGenerator.generateWorkflowYaml("develop", BuildVariant.RELEASE)
        assertTrue(yaml.contains("branches: [ \"develop\" ]"))
        assertTrue(yaml.contains("assembleRelease"))
    }
}
