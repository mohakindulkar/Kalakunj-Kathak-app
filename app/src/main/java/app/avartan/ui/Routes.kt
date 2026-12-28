package app.avartan.ui

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable sealed interface Route : NavKey {
    @Serializable data object Welcome : Route
    @Serializable data object TeacherTour : Route
    @Serializable data object SetUpClass : Route
    @Serializable data object StudentTour : Route
    @Serializable data object Join : Route

    @Serializable data object TeacherHome : Route
    @Serializable data class Roll(val batchId: String, val date: String) : Route
    @Serializable data class ScanPasses(val batchId: String, val date: String) : Route
    @Serializable data class StudentPage(val id: String) : Route
    @Serializable data class EditStudent(val id: String? = null, val batchId: String? = null) : Route
    @Serializable data class Invite(val id: String) : Route
    @Serializable data object Batches : Route
    @Serializable data class EditBatch(val id: String? = null) : Route
    @Serializable data class RecordPayment(val studentId: String? = null) : Route
    @Serializable data class Receipt(val paymentId: String) : Route
    @Serializable data class NewNotice(val kind: String = "General") : Route
    @Serializable data object Study : Route
    @Serializable data object NewMaterial : Route
    @Serializable data class EditExam(val id: String? = null) : Route
    @Serializable data class ExamPage(val id: String) : Route

    @Serializable data object StudentHome : Route
    @Serializable data class Pay(val claim: Boolean = false) : Route
    @Serializable data object MyPass : Route
    @Serializable data object MyAttendance : Route

    @Serializable data object Settings : Route
    @Serializable data object Reminders : Route
    @Serializable data object More : Route
    @Serializable data object EditInstitute : Route
    @Serializable data object PaymentSetup : Route
    @Serializable data object Backup : Route
}
