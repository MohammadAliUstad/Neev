package com.yugentech.neev.data

import com.yugentech.neev.logic.pay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

/** A made-up house under construction, to try the app with. Every row belongs to [project]. */
data class SampleProject(
    val project: Project,
    val parties: List<Party>,
    val workers: List<Worker>,
    val attendance: List<Attendance>,
    val money: List<MoneyEntry>,
    val materials: List<Material>,
    val moves: List<MaterialMove>,
    val requests: List<MaterialRequest>,
    val tasks: List<Task>,
    val progress: List<TaskProgress>,
    val notes: List<DayNote>
)

/** How many days before today the sample site started: six weeks of work, today included. */
private const val LAST_DAY = 41

/** Ids are fixed, so adding the sample a second time replaces it instead of making a copy. */
private const val SAMPLE = "sample-"

private class SampleWorker(val worker: Worker, val from: Int, val skilled: Boolean)

private class SampleMaterial(val material: Material, val price: Long, val supplierId: String)

/**
 * A small house six weeks into construction, ending [today]: footings and plinth done, ground floor
 * columns running late, slab and brickwork under way. Names are invented and phone numbers left
 * empty, so nobody real can be called from it. Sundays are days off.
 */
fun sampleProject(today: LocalDate): SampleProject {
    val start = today.minusDays(LAST_DAY.toLong())
    val projectId = SAMPLE + "project"

    fun day(d: Int): LocalDate = start.plusDays(d.toLong())

    /** Day [d], moved off a Sunday: back to Saturday, or on to Monday for the first day. */
    fun work(d: Int): LocalDate = day(d).let {
        if (it.dayOfWeek != DayOfWeek.SUNDAY) it else if (d == 0) it.plusDays(1) else it.minusDays(1)
    }

    fun workingDays(from: Int, to: Int): List<LocalDate> =
        (from..minOf(to, LAST_DAY)).map(::day).filter { it.dayOfWeek != DayOfWeek.SUNDAY }

    /** A creation time on [date], so lists sorted by it keep the order things were added. */
    fun stamp(date: LocalDate, order: Int): Long =
        date.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli() + order * 60_000L

    val project = Project(
        id = projectId,
        name = "Sample: Mehra house",
        client = "Mehra family (sample)",
        address = "Plot 14, Sample Layout",
        contractValue = 24_00_000_00,
        startDate = work(0),
        createdAt = stamp(work(0), 0)
    )

    // Parties are shared by all projects, so each says "(sample)" in its name.
    val client = Party(SAMPLE + "client", "Mehra family (sample)", type = PartyType.CLIENT)
    val cementSteel = Party(SAMPLE + "supplier-steel", "Balaji Cement and Steel (sample)", type = PartyType.SUPPLIER)
    val sandBricks = Party(SAMPLE + "supplier-sand", "Ganesh Sand and Bricks (sample)", type = PartyType.SUPPLIER)
    val plumber = Party(SAMPLE + "plumber", "Ajay Plumbing Works (sample)", type = PartyType.SUBCONTRACTOR)
    val electrician = Party(SAMPLE + "electrician", "Shine Electricals (sample)", type = PartyType.SUBCONTRACTOR)
    val parties = listOf(client, cementSteel, sandBricks, plumber, electrician)

    // Workers, with the day each joined the site. Wages are per day, in paise.
    fun worker(n: Int, name: String, trade: String, wage: Long, from: Int, skilled: Boolean) = SampleWorker(
        Worker(id = SAMPLE + "worker-$n", projectId = projectId, name = name, trade = trade, dailyWage = wage * 100),
        from, skilled
    )
    val crew = listOf(
        worker(1, "Ramesh Yadav", "Mason", 900, from = 0, skilled = true),
        worker(2, "Suresh Gowda", "Mason", 900, from = 0, skilled = true),
        worker(3, "Kamla Bai", "Helper", 550, from = 0, skilled = false),
        worker(4, "Pappu Singh", "Helper", 550, from = 0, skilled = false),
        worker(5, "Imran Khan", "Bar bender", 800, from = 8, skilled = true),
        worker(6, "Lakshmi Naik", "Helper", 550, from = 14, skilled = false),
        worker(7, "Joseph D'Souza", "Carpenter", 850, from = 24, skilled = true)
    )

    // A muster roll with the odd absence, half day and two hours of overtime.
    val attendance = crew.flatMapIndexed { i, sample ->
        workingDays(sample.from, LAST_DAY).mapIndexed { k, date ->
            val presence = when {
                (k + i * 4) % 12 == 7 -> Presence.ABSENT
                (k + i * 3) % 9 == 4 -> Presence.HALF
                else -> Presence.PRESENT
            }
            val overtime = if (sample.skilled && presence == Presence.PRESENT && (k + i) % 7 == 3) 2 else 0
            Attendance(sample.worker.id, date, projectId, presence, overtime, sample.worker.dailyWage)
        }
    }

    val money = mutableListOf<MoneyEntry>()
    fun entry(date: LocalDate, type: MoneyType, paise: Long, note: String, partyId: String? = null, workerId: String? = null) {
        money += MoneyEntry(
            id = SAMPLE + "money-${money.size + 1}", projectId = projectId, type = type, amount = paise,
            date = date, partyId = partyId, workerId = workerId, note = note, createdAt = stamp(date, money.size)
        )
    }

    // Materials, each bought from one supplier at one price per unit (paise).
    fun material(key: String, name: String, unit: String, price: Long, supplier: Party) = SampleMaterial(
        Material(id = SAMPLE + key, projectId = projectId, name = name, unit = unit), price * 100, supplier.id
    )
    val cement = material("cement", "Cement (OPC 53)", "bags", 380, cementSteel)
    val steel = material("steel", "TMT steel", "kg", 62, cementSteel)
    val wire = material("wire", "Binding wire", "kg", 85, cementSteel)
    val sand = material("sand", "M-sand", "tonnes", 1_450, sandBricks)
    val aggregate = material("aggregate", "20 mm aggregate", "tonnes", 1_300, sandBricks)
    val bricks = material("bricks", "Red bricks", "nos", 9, sandBricks)

    val moves = mutableListOf<MaterialMove>()
    fun move(sample: SampleMaterial, type: MoveType, quantity: Double, date: LocalDate) {
        moves += MaterialMove(
            id = SAMPLE + "move-${moves.size + 1}", projectId = projectId, materialId = sample.material.id,
            type = type, quantity = quantity, date = date, createdAt = stamp(date, moves.size)
        )
    }

    /** A delivery, and the supplier's bill for it on the same day. */
    fun receive(sample: SampleMaterial, d: Int, quantity: Int) {
        val date = work(d)
        move(sample, MoveType.RECEIVED, quantity.toDouble(), date)
        val material = sample.material
        entry(date, MoneyType.PURCHASE_BILL, quantity * sample.price, "$quantity ${material.unit} ${material.name.lowercase()}", sample.supplierId)
    }

    /** The same amount used on every working day from [from] to [to]. */
    fun use(sample: SampleMaterial, from: Int, to: Int, perDay: Double) {
        workingDays(from, to).forEach { move(sample, MoveType.USED, perDay, it) }
    }

    // Deliveries always come before the material is needed.
    receive(cement, 1, 150); receive(cement, 15, 150); receive(cement, 33, 100)
    receive(steel, 8, 1_500); receive(steel, 24, 1_200); receive(steel, 36, 1_500)
    receive(wire, 8, 50); receive(wire, 36, 40)
    receive(sand, 2, 20); receive(sand, 17, 20); receive(sand, 32, 15)
    receive(aggregate, 2, 15); receive(aggregate, 17, 15)
    receive(bricks, 22, 8_000); receive(bricks, 33, 6_000)

    // Footings (days 9-15), plinth (16-22), plinth masonry (23-25), columns (26-31), slab and brickwork (34-41).
    use(cement, 9, 15, 12.0); use(cement, 16, 22, 10.0); use(cement, 26, 31, 6.0); use(cement, 34, 41, 5.0)
    use(steel, 10, 14, 150.0); use(steel, 16, 21, 100.0); use(steel, 26, 31, 80.0); use(steel, 37, 41, 250.0)
    use(wire, 10, 14, 3.0); use(wire, 16, 21, 2.0); use(wire, 26, 31, 2.0); use(wire, 37, 41, 4.0)
    use(sand, 9, 22, 1.5); use(sand, 26, 31, 0.8); use(sand, 34, 41, 1.2)
    use(aggregate, 9, 22, 1.2); use(aggregate, 26, 31, 0.7)
    use(bricks, 23, 25, 800.0); use(bricks, 34, 41, 700.0)

    // The client is billed in stages; the latest bill isn't paid yet.
    entry(work(0), MoneyType.SALES_INVOICE, 3_00_000_00, "Mobilisation advance", client.id)
    entry(work(3), MoneyType.RECEIVED, 3_00_000_00, "Advance, bank transfer", client.id)
    entry(work(21), MoneyType.SALES_INVOICE, 4_00_000_00, "Stage 2: plinth complete", client.id)
    entry(work(25), MoneyType.RECEIVED, 4_00_000_00, "Stage 2, cheque", client.id)
    entry(work(39), MoneyType.SALES_INVOICE, 3_50_000_00, "Stage 3: ground floor columns", client.id)

    // Suppliers and subcontractors are paid in part, so both are still owed something.
    entry(work(5), MoneyType.PAID, 57_000_00, "Part payment", cementSteel.id)
    entry(work(20), MoneyType.PAID, 1_50_000_00, "Part payment", cementSteel.id)
    entry(work(34), MoneyType.PAID, 1_00_000_00, "Part payment", cementSteel.id)
    entry(work(6), MoneyType.PAID, 48_000_00, "Part payment", sandBricks.id)
    entry(work(25), MoneyType.PAID, 1_00_000_00, "Part payment", sandBricks.id)
    entry(work(30), MoneyType.SUBCONTRACT_BILL, 45_000_00, "Sleeves and drainage lines", plumber.id)
    entry(work(35), MoneyType.PAID, 25_000_00, "Advance against bill", plumber.id)
    entry(work(37), MoneyType.SUBCONTRACT_BILL, 38_000_00, "Conduits in ground floor slab", electrician.id)
    entry(work(39), MoneyType.PAID, 15_000_00, "Advance against bill", electrician.id)

    // Small site expenses.
    entry(work(1), MoneyType.EXPENSE, 2_100_00, "Bhoomi pooja")
    entry(work(4), MoneyType.EXPENSE, 7_200_00, "JCB hire, 6 hours")
    entry(work(7), MoneyType.EXPENSE, 1_800_00, "Diesel for mixer")
    listOf(12, 19, 26, 33, 40).forEach { entry(work(it), MoneyType.EXPENSE, 600_00, "Tea and water") }
    entry(work(21), MoneyType.EXPENSE, 1_200_00, "Water tanker for curing")
    entry(work(28), MoneyType.EXPENSE, 1_800_00, "Diesel for mixer")
    entry(work(36), MoneyType.EXPENSE, 9_500_00, "Shuttering plates hire")

    // Wages are paid every Saturday before today, rounded down to ₹500, so a little is always due.
    workingDays(0, LAST_DAY - 1).filter { it.dayOfWeek == DayOfWeek.SATURDAY }.forEach { saturday ->
        crew.forEach { sample ->
            val earned = attendance
                .filter { it.workerId == sample.worker.id && it.date > saturday.minusDays(7) && it.date <= saturday }
                .sumOf { it.pay }
            val paid = earned / 500_00 * 500_00
            if (paid > 0) entry(saturday, MoneyType.WAGE, paid, "Weekly wages", workerId = sample.worker.id)
        }
    }

    // The "To order" list: three still to order and one already delivered. One person runs the site, so nothing waits for approval.
    fun request(n: Int, sample: SampleMaterial, quantity: Double, neededBy: LocalDate, status: RequestStatus, made: LocalDate) =
        MaterialRequest(
            id = SAMPLE + "request-$n", projectId = projectId, materialId = sample.material.id, quantity = quantity,
            neededBy = neededBy, status = status, createdAt = stamp(made, n)
        )
    val requests = listOf(
        request(2, cement, 100.0, work(33), RequestStatus.RECEIVED, work(30)),
        request(3, bricks, 8_000.0, today.plusDays(4), RequestStatus.APPROVED, work(38)),
        request(4, cement, 150.0, today.plusDays(3), RequestStatus.APPROVED, work(LAST_DAY)),
        request(5, steel, 1_500.0, today.plusDays(6), RequestStatus.APPROVED, work(LAST_DAY))
    )

    // Tasks in order of work. Quantities are whole numbers, so a finished task adds up exactly.
    val progress = mutableListOf<TaskProgress>()
    fun task(n: Int, name: String, unit: String, planned: Int, due: LocalDate) = Task(
        id = SAMPLE + "task-$n", projectId = projectId, name = name, unit = unit,
        plannedQuantity = planned.toDouble(), dueDate = due, createdAt = stamp(work(0), n)
    )

    /** [total] of work spread over the working days from [from] to [to], the remainder on the last day. */
    fun log(task: Task, total: Int, from: Int, to: Int) {
        val days = workingDays(from, to)
        days.forEachIndexed { index, date ->
            val share = total / days.size + if (index == days.lastIndex) total % days.size else 0
            if (share > 0) {
                progress += TaskProgress(
                    id = SAMPLE + "progress-${progress.size + 1}", projectId = projectId,
                    taskId = task.id, quantity = share.toDouble(), date = date
                )
            }
        }
    }

    val clearing = task(1, "Site clearing and marking", "sqft", 1_200, work(3))
    val excavation = task(2, "Excavation for footings", "cu m", 90, work(8))
    val footings = task(3, "PCC and footings", "cu m", 18, work(15))
    val plinth = task(4, "Plinth beams", "cu m", 14, work(22))
    val filling = task(5, "Plinth masonry and filling", "cu m", 60, work(27))
    val columns = task(6, "Ground floor columns", "nos", 16, work(32))
    val sleeves = task(7, "Plumbing sleeves and slab conduits", "points", 40, work(39))
    val slab = task(8, "Ground floor roof slab", "sqft", 1_100, today.plusDays(7))
    val brickwork = task(9, "Ground floor brickwork", "sqft", 2_400, today.plusDays(20))
    val tasks = listOf(clearing, excavation, footings, plinth, filling, columns, sleeves, slab, brickwork)

    log(clearing, 1_200, 0, 2)
    log(excavation, 90, 2, 8)
    log(footings, 18, 9, 15)
    log(plinth, 14, 16, 22)
    log(filling, 60, 23, 26)
    log(columns, 12, 26, 35) // 12 of 16 by a due date already passed: late
    log(sleeves, 40, 30, 38)
    log(slab, 600, 36, LAST_DAY)
    log(brickwork, 450, 34, LAST_DAY)

    val notes = listOf(
        0 to "Bhoomi pooja in the morning. Site cleared and marked out with the client. (Sample project.)",
        9 to "Rain after 3 pm, excavation stopped early. Pumped out the pits.",
        15 to "Footings poured. Engineer checked steel before concreting.",
        21 to "Plinth beams done. Client visited and approved stage 2 bill.",
        33 to "Cement ran short in the evening. 100 bags arrived on request.",
        38 to "Slab shuttering started. Electrician laying conduits.",
        LAST_DAY to "Steel for slab being tied. Two columns still to cast."
    ).map { (d, text) -> DayNote(projectId, work(d), text) }.distinctBy { it.date }

    return SampleProject(
        project = project,
        parties = parties,
        workers = crew.map { it.worker },
        attendance = attendance,
        money = money,
        materials = listOf(cement, steel, wire, sand, aggregate, bricks).map { it.material },
        moves = moves,
        requests = requests,
        tasks = tasks,
        progress = progress,
        notes = notes
    )
}
