package com.actionpulse.app

import com.actionpulse.app.core.util.DispatchInputType
import com.actionpulse.app.core.util.WorkflowYamlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowYamlParserTest {

    @Test
    fun parsesWorkflowDispatchInputs() {
        val yaml = """
            name: Release Build
            on:
              push:
                branches: [main]
              workflow_dispatch:
                inputs:
                  build_type:
                    description: 'Build variant'
                    required: true
                    default: 'debug'
                    type: choice
                    options:
                      - debug
                      - release
                  run_tests:
                    description: "Run unit test suite"
                    type: boolean
                    default: true
                  version_note:
                    description: Optional release note
                    required: false
            jobs:
              build:
                runs-on: ubuntu-latest
        """.trimIndent()

        assertTrue(WorkflowYamlParser.supportsManualDispatch(yaml))
        val inputs = WorkflowYamlParser.parseDispatchInputs(yaml)
        assertEquals(3, inputs.size)

        assertEquals("build_type", inputs[0].name)
        assertEquals(DispatchInputType.CHOICE, inputs[0].type)
        assertTrue(inputs[0].required)
        assertEquals(listOf("debug", "release"), inputs[0].options)

        assertEquals("run_tests", inputs[1].name)
        assertEquals(DispatchInputType.BOOLEAN, inputs[1].type)
        assertEquals("true", inputs[1].defaultValue)

        assertEquals("version_note", inputs[2].name)
        assertEquals(DispatchInputType.STRING, inputs[2].type)
        assertFalse(inputs[2].required)
    }

    @Test
    fun detectsAbsenceOfManualDispatch() {
        val yaml = """
            name: CI
            on:
              push:
                branches: [main]
        """.trimIndent()

        assertFalse(WorkflowYamlParser.supportsManualDispatch(yaml))
        assertTrue(WorkflowYamlParser.parseDispatchInputs(yaml).isEmpty())
    }
}
