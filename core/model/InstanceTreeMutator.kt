package com.rexity.mobilestudio.core.model

import java.util.UUID

object InstanceTreeMutator {

    fun findById(roots: List<RobloxInstance>, id: String): RobloxInstance? {
        for (node in roots) {
            if (node.id == id) return node
            val found = findById(node.children, id)
            if (found != null) return found
        }
        return null
    }

    fun collectAllScripts(roots: List<RobloxInstance>): List<RobloxInstance> {
        val result = mutableListOf<RobloxInstance>()
        fun traverse(nodes: List<RobloxInstance>) {
            for (node in nodes) {
                if (node.className.isScript) result.add(node)
                traverse(node.children)
            }
        }
        traverse(roots)
        return result
    }

    fun updateInstance(
        roots: List<RobloxInstance>,
        targetId: String,
        transform: (RobloxInstance) -> RobloxInstance
    ): List<RobloxInstance> {
        return roots.map { node ->
            if (node.id == targetId) {
                transform(node)
            } else if (node.children.isNotEmpty()) {
                node.copy(children = updateInstance(node.children, targetId, transform))
            } else {
                node
            }
        }
    }

    fun insertChild(
        roots: List<RobloxInstance>,
        parentId: String,
        newChild: RobloxInstance
    ): List<RobloxInstance> {
        return updateInstance(roots, parentId) { parent ->
            parent.copy(children = parent.children + newChild)
        }
    }

    fun deleteInstance(
        roots: List<RobloxInstance>,
        targetId: String
    ): List<RobloxInstance> {
        return roots
            .filterNot { it.id == targetId && !isProtectedService(it.className) }
            .map { node ->
                if (node.children.isNotEmpty()) {
                    node.copy(children = deleteInstance(node.children, targetId))
                } else {
                    node
                }
            }
    }

    fun duplicateInstance(
        roots: List<RobloxInstance>,
        targetId: String
    ): List<RobloxInstance> {
        val result = mutableListOf<RobloxInstance>()
        for (node in roots) {
            result.add(
                if (node.children.isNotEmpty()) {
                    node.copy(children = duplicateInstance(node.children, targetId))
                } else {
                    node
                }
            )
            if (node.id == targetId && !isProtectedService(node.className)) {
                result.add(deepClone(node, appendCopySuffix = true))
            }
        }
        return result
    }

    fun reparentInstance(
        roots: List<RobloxInstance>,
        instanceId: String,
        newParentId: String
    ): List<RobloxInstance> {
        if (instanceId == newParentId) return roots
        val target = findById(roots, instanceId) ?: return roots
        if (isProtectedService(target.className)) return roots
        // Prevent moving a parent into its own descendant
        if (findById(target.children, newParentId) != null) return roots

        val withoutTarget = deleteInstance(roots, instanceId)
        return insertChild(withoutTarget, newParentId, target)
    }

    private fun deepClone(node: RobloxInstance, appendCopySuffix: Boolean): RobloxInstance {
        return node.copy(
            id = UUID.randomUUID().toString(),
            name = if (appendCopySuffix) "${node.name} (Copy)" else node.name,
            children = node.children.map { deepClone(it, appendCopySuffix = false) }
        )
    }

    fun isProtectedService(clazz: InstanceClass): Boolean = clazz in setOf(
        InstanceClass.Workspace,
        InstanceClass.Players,
        InstanceClass.Lighting,
        InstanceClass.ReplicatedStorage,
        InstanceClass.ServerScriptService,
        InstanceClass.ServerStorage,
        InstanceClass.StarterGui,
        InstanceClass.StarterPack,
        InstanceClass.StarterPlayer,
        InstanceClass.SoundService
    )
}
