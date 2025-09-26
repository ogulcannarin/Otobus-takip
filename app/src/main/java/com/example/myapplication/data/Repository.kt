package com.example.myapplication.data

import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class BusRepository {
    private val allStops = listOf(
        Stop(id = "1", name = "Merkez Durak"),
        Stop(id = "2", name = "Üniversite"),
        Stop(id = "3", name = "Stadyum"),
        Stop(id = "4", name = "Otogar"),
        Stop(id = "5", name = "Hastane")
    )

    fun searchStops(query: String): List<Stop> =
        if (query.isBlank()) allStops else allStops.filter { it.name.contains(query, ignoreCase = true) }

    fun getArrivals(stopId: String): List<Arrival> = listOf(
        Arrival("Hat 10", 3),
        Arrival("Hat 27", 7),
        Arrival("Hat 45", 12)
    )

    fun getLineMovements(lineName: String): List<String> = listOf(
        "Başlangıç: Merkez (08:00)",
        "Üniversite (08:10)",
        "Stadyum (08:18)",
        "Otogar (08:26)",
        "Hastane (08:35)",
        "Bitiş: Merkez (08:50)"
    )
}

data class CardApplication(
    val fullName: String,
    val idNumber: String,
    val email: String,
    val phone: String,
    val acceptedKvkk: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class TopUpRequest(
    val email: String,
    val amount: Double,
    val code: String,
    val status: String = "pending",
    val timestamp: Long = System.currentTimeMillis()
)

object FirebaseRepository {
    private val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
    private const val COLLECTION = "card_applications"
    private const val TOPUP_COLLECTION = "topup_requests"
    private const val TRANSACTIONS_COLLECTION = "transactions"
    private const val BALANCES_COLLECTION = "balances"

    suspend fun submitApplication(app: CardApplication): Result<Unit> {
        return try {
            val data = hashMapOf(
                "fullName" to app.fullName,
                "idNumber" to app.idNumber,
                "email" to app.email,
                "phone" to app.phone,
                "acceptedKvkk" to app.acceptedKvkk,
                "timestamp" to app.timestamp
            )
            
            db.collection(COLLECTION)
                .add(data)
                .await()
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Creates a top-up request and returns the generated verification code.
     * In a real app, you would send this code via email service (Cloud Functions / 3rd party).
     */
    suspend fun requestTopUpCode(email: String, amount: Double): Result<String> {
        return try {
            val code = (100000 + Random.nextInt(900000)).toString()
            val data = hashMapOf(
                "email" to email,
                "amount" to amount,
                "code" to code,
                "status" to "pending",
                "timestamp" to System.currentTimeMillis()
            )
            db.collection(TOPUP_COLLECTION).add(data).await()
            Result.success(code)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Confirms a pending top-up request by matching email+code. Marks request completed and
     * stores a transaction record.
     */
    suspend fun confirmTopUp(email: String, code: String): Result<Unit> {
        return try {
            val query = db.collection(TOPUP_COLLECTION)
                .whereEqualTo("email", email)
                .whereEqualTo("code", code)
                .whereEqualTo("status", "pending")
                .limit(1)
                .get()
                .await()

            val doc = query.documents.firstOrNull() ?: return Result.failure(Exception("Kod bulunamadı veya zaten kullanıldı"))
            val amount = doc.getDouble("amount") ?: 0.0

            db.runBatch { batch ->
                batch.update(doc.reference, mapOf("status" to "completed"))
                val tx = hashMapOf(
                    "email" to email,
                    "amount" to amount,
                    "type" to "topup",
                    "timestamp" to System.currentTimeMillis()
                )
                val txRef = db.collection(TRANSACTIONS_COLLECTION).document()
                batch.set(txRef, tx)

                // Increment user's balance atomically
                val balRef = db.collection(BALANCES_COLLECTION).document(email)
                batch.set(
                    balRef,
                    mapOf("balance" to com.google.firebase.firestore.FieldValue.increment(amount)),
                    com.google.firebase.firestore.SetOptions.merge()
                )
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getBalance(email: String): Result<Double> {
        return try {
            val doc = db.collection(BALANCES_COLLECTION).document(email).get().await()
            val bal = doc.getDouble("balance") ?: 0.0
            Result.success(bal)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}