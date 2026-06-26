package com.xinghan.plugin.toolwindow

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Font
import java.awt.Insets
import javax.swing.BorderFactory
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.SwingUtilities

class XinghanOutputPanel : JPanel(BorderLayout()) {

    private val textArea = JTextArea().apply {
        isEditable = false
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        background = Color(30, 30, 30)
        foreground = Color(204, 204, 204)
        margin = Insets(6, 10, 6, 10)
        lineWrap = true
        wrapStyleWord = false
    }

    private val scrollPane = JScrollPane(textArea).apply {
        border = BorderFactory.createEmptyBorder()
        background = Color(30, 30, 30)
    }

    init {
        background = Color(30, 30, 30)
        add(scrollPane, BorderLayout.CENTER)
    }

    fun clear() {
        SwingUtilities.invokeLater { textArea.text = "" }
    }

    fun append(text: String) {
        SwingUtilities.invokeLater {
            textArea.append(text)
            textArea.caretPosition = textArea.document.length
        }
    }

    fun appendLine(line: String) {
        append("$line\n")
    }
}
