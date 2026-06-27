package com.xinghan.plugin.toolwindow

import com.intellij.icons.AllIcons
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import com.xinghan.plugin.model.DeviceFileInfo
import com.xinghan.plugin.model.PortInfo
import com.xinghan.plugin.services.XinghanService
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import javax.swing.*
import javax.swing.event.TreeExpansionEvent
import javax.swing.event.TreeExpansionListener
import javax.swing.tree.*

private val CONTAINERS = listOf("container1", "container2", "container3", "container4", "container5")

// ---------- 树节点数据类型 ----------

sealed class DeviceTreeData
data class PortData(val info: PortInfo) : DeviceTreeData()
data class ContainerData(val port: String, val container: String) : DeviceTreeData()
data class FileData(val port: String, val container: String, val name: String, val size: String) : DeviceTreeData()
object LoadingData : DeviceTreeData()
data class MessageData(val text: String, val sub: String? = null) : DeviceTreeData()

// ---------- 树格子渲染器 ----------

private class DeviceFileTreeRenderer : DefaultTreeCellRenderer() {
    override fun getTreeCellRendererComponent(
        tree: JTree, value: Any?, selected: Boolean, expanded: Boolean,
        leaf: Boolean, row: Int, hasFocus: Boolean
    ): Component {
        super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus)
        val node = value as? DefaultMutableTreeNode ?: return this
        when (val data = node.userObject) {
            is PortData -> { icon = AllIcons.Nodes.Plugin; text = data.info.label() }
            is ContainerData -> { icon = AllIcons.Nodes.Folder; text = data.container }
            is FileData -> {
                icon = AllIcons.FileTypes.Text
                text = data.name
                toolTipText = "${data.container}/${data.name}  (${data.size} B)"
            }
            LoadingData -> { icon = AllIcons.Process.Step_1; text = "正在加载..." }
            is MessageData -> {
                icon = AllIcons.General.Information
                text = data.text
                if (data.sub != null) toolTipText = data.sub
            }
            else -> {}
        }
        background = if (selected) UIManager.getColor("Tree.selectionBackground") else Color(30, 30, 30)
        foreground = if (selected) UIManager.getColor("Tree.selectionForeground") else Color(204, 204, 204)
        return this
    }
}

// ---------- 主面板 ----------

class DeviceFilesPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val rootNode = DefaultMutableTreeNode("root")
    private val treeModel = DefaultTreeModel(rootNode)
    private val tree = JTree(treeModel).apply {
        isRootVisible = false
        showsRootHandles = true
        cellRenderer = DeviceFileTreeRenderer()
        background = Color(30, 30, 30)
    }

    init {
        background = Color(30, 30, 30)

        // 工具栏
        val toolbar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            background = Color(45, 45, 45)
        }
        val refreshBtn = JButton(AllIcons.Actions.Refresh).apply {
            toolTipText = "刷新设备文件列表"
            isBorderPainted = false; isFocusPainted = false; isContentAreaFilled = false
            preferredSize = Dimension(24, 24)
        }
        refreshBtn.addActionListener { refresh() }
        toolbar.add(refreshBtn)

        val scrollPane = JScrollPane(tree).apply {
            border = BorderFactory.createEmptyBorder()
            background = Color(30, 30, 30)
            viewport.background = Color(30, 30, 30)
        }

        add(toolbar, BorderLayout.NORTH)
        add(scrollPane, BorderLayout.CENTER)

        // 懒加载：展开容器节点时加载文件
        tree.addTreeExpansionListener(object : TreeExpansionListener {
            override fun treeExpanded(event: TreeExpansionEvent) {
                val node = event.path.lastPathComponent as? DefaultMutableTreeNode ?: return
                val data = node.userObject as? ContainerData ?: return
                val firstChild = node.firstChild as? DefaultMutableTreeNode ?: return
                if (firstChild.userObject !is LoadingData) return
                loadContainerFiles(node, data.port, data.container)
            }
            override fun treeCollapsed(event: TreeExpansionEvent) {}
        })

        // 双击打开文件；右键上下文菜单
        tree.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount < 2) return
                val path = tree.getPathForLocation(e.x, e.y) ?: return
                val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return
                val data = node.userObject as? FileData ?: return
                openDeviceFile(data)
            }

            override fun mouseReleased(e: MouseEvent) {
                if (!SwingUtilities.isRightMouseButton(e)) return
                val path = tree.getPathForLocation(e.x, e.y) ?: return
                tree.selectionPath = path
                val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return
                val data = node.userObject as? FileData ?: return
                showContextMenu(e, data)
            }
        })

        // 初始加载
        refresh()
    }

    fun refresh() {
        rootNode.removeAllChildren()
        rootNode.add(DefaultMutableTreeNode(LoadingData))
        treeModel.nodeStructureChanged(rootNode)

        ApplicationManager.getApplication().executeOnPooledThread {
            val ports: List<PortInfo> = try {
                XinghanService.getInstance(project).listXinghanPorts()
            } catch (_: Exception) { emptyList() }

            SwingUtilities.invokeLater {
                rootNode.removeAllChildren()
                when {
                    ports.isEmpty() -> rootNode.add(DefaultMutableTreeNode(
                        MessageData("没有连接控制器", "请连接 USB 线并点击刷新")))
                    ports.size == 1 -> {
                        val port = ports[0].device
                        for (c in CONTAINERS) {
                            val cn = DefaultMutableTreeNode(ContainerData(port, c))
                            cn.add(DefaultMutableTreeNode(LoadingData))
                            rootNode.add(cn)
                        }
                    }
                    else -> {
                        for (p in ports) {
                            val pn = DefaultMutableTreeNode(PortData(p))
                            for (c in CONTAINERS) {
                                val cn = DefaultMutableTreeNode(ContainerData(p.device, c))
                                cn.add(DefaultMutableTreeNode(LoadingData))
                                pn.add(cn)
                            }
                            rootNode.add(pn)
                        }
                    }
                }
                treeModel.nodeStructureChanged(rootNode)
            }
        }
    }

    private fun loadContainerFiles(node: DefaultMutableTreeNode, port: String, container: String) {
        ApplicationManager.getApplication().executeOnPooledThread {
            val files: List<DeviceFileInfo>? = try {
                XinghanService.getInstance(project).listDeviceFiles(port, container)
                    .filter { it.name.endsWith(".py", ignoreCase = true) }
            } catch (_: Exception) { null }

            SwingUtilities.invokeLater {
                node.removeAllChildren()
                when {
                    files == null -> node.add(DefaultMutableTreeNode(MessageData("无法获取列表")))
                    files.isEmpty() -> node.add(DefaultMutableTreeNode(MessageData("（空）")))
                    else -> files.forEach { f ->
                        node.add(DefaultMutableTreeNode(FileData(port, container, f.name, f.size)))
                    }
                }
                treeModel.nodeStructureChanged(node)
            }
        }
    }

    private fun showContextMenu(e: MouseEvent, data: FileData) {
        val menu = JPopupMenu()
        menu.background = Color(45, 45, 45)

        menu.add(JMenuItem("打开").apply {
            addActionListener { openDeviceFile(data) }
        })
        menu.add(JMenuItem("重命名").apply {
            addActionListener { renameDeviceFile(data) }
        })
        menu.addSeparator()
        menu.add(JMenuItem("删除").apply {
            foreground = Color(255, 100, 100)
            addActionListener { deleteDeviceFile(data) }
        })
        menu.show(tree, e.x, e.y)
    }

    private fun openDeviceFile(data: FileData) {
        ApplicationManager.getApplication().executeOnPooledThread {
            val content = XinghanService.getInstance(project).readDeviceFile(data.port, data.container, data.name)
            if (content == null) {
                SwingUtilities.invokeLater {
                    Messages.showErrorDialog(project, "无法从设备读取文件：${data.name}", "星瀚助手")
                }
                return@executeOnPooledThread
            }
            val tempDir = File(System.getProperty("java.io.tmpdir"), "xinghan-plugin/device-files/${data.container}")
            tempDir.mkdirs()
            val tempFile = File(tempDir, data.name)
            tempFile.writeText(content, Charsets.UTF_8)

            SwingUtilities.invokeLater {
                val vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(tempFile)
                if (vf != null) {
                    FileEditorManager.getInstance(project).openFile(vf, true)
                } else {
                    Messages.showErrorDialog(project, "无法在编辑器中打开临时文件。", "星瀚助手")
                }
            }
        }
    }

    private fun deleteDeviceFile(data: FileData) {
        val confirm = Messages.showYesNoDialog(
            project,
            "确定要删除 ${data.container}/${data.name} 吗？",
            "删除文件", Messages.getWarningIcon()
        )
        if (confirm != Messages.YES) return

        ApplicationManager.getApplication().executeOnPooledThread {
            val rc = XinghanService.getInstance(project).deleteDeviceFile(data.port, data.container, data.name)
            SwingUtilities.invokeLater {
                if (rc == 0) refresh()
                else Messages.showErrorDialog(project, "删除失败（退出码 $rc）。", "星瀚助手")
            }
        }
    }

    private fun renameDeviceFile(data: FileData) {
        val newName = Messages.showInputDialog(
            project, "将 ${data.container}/${data.name} 改名为：",
            "重命名文件", Messages.getQuestionIcon(), data.name, null
        ) ?: return

        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == data.name) return
        if (!trimmed.endsWith(".py", ignoreCase = true)) {
            Messages.showErrorDialog(project, "文件名必须以 .py 结尾。", "星瀚助手"); return
        }
        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
            Messages.showErrorDialog(project, "文件名包含非法字符。", "星瀚助手"); return
        }

        ApplicationManager.getApplication().executeOnPooledThread {
            val rc = XinghanService.getInstance(project).renameDeviceFile(data.port, data.container, data.name, trimmed)
            SwingUtilities.invokeLater {
                if (rc == 0) refresh()
                else Messages.showErrorDialog(project, "重命名失败（退出码 $rc）。", "星瀚助手")
            }
        }
    }
}
