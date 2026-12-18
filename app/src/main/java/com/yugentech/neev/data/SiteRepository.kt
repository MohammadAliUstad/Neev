package com.yugentech.neev.data

import com.yugentech.neev.logic.ProjectData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The one way in to saved data, so cloud sync can be added here without touching the screens. */
class SiteRepository(val dao: SiteDao, val bills: BillDao) {

    /** Everything about one project, or null once it is deleted. */
    fun projectData(id: String): Flow<ProjectData?> {
        val base = combine(dao.project(id), dao.parties(), dao.money(id), dao.photos(id)) { project, parties, money, photos ->
            project?.let { ProjectData(project = it, parties = parties, money = money, photos = photos) }
        }
        val labour = combine(dao.workers(id), dao.attendance(id)) { workers, attendance -> workers to attendance }
        val stock = combine(dao.materials(id), dao.moves(id), dao.requests(id)) { materials, moves, requests ->
            Triple(materials, moves, requests)
        }
        val work = combine(dao.tasks(id), dao.progress(id), dao.notes(id)) { tasks, progress, notes ->
            Triple(tasks, progress, notes)
        }
        return combine(base, labour, stock, work) { data, (workers, attendance), (materials, moves, requests), (tasks, progress, notes) ->
            data?.copy(
                workers = workers, attendance = attendance,
                materials = materials, moves = moves, requests = requests,
                tasks = tasks, progress = progress, notes = notes
            )
        }
    }
}
