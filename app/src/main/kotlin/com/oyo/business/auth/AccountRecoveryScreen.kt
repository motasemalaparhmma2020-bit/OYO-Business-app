package com.oyo.business.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 👤 نموذج حساب المستخدم
data class UserAccount(
    val userId: String,
    val email: String,
    val phone: String,
    val name: String,
    val createdDate: String
)

// 🔐 رمز الاسترجاع
data class RecoveryCode(
    val codeId: String,
    val userId: String,
    val code: String,
    val createdAt: String,
    val expiresAt: String,
    val attempts: Int = 0,
    val maxAttempts: Int = 3,
    val isUsed: Boolean = false
)

// 🔄 جلسة الاسترجاع
data class RecoverySession(
    val sessionId: String,
    val userId: String,
    val step: Int, // 1=البحث, 2=اختيار الطريقة, 3=التحقق, 4=تعيين كلمة مرور, 5=نجح
    val method: String? = null, // "email" أو "sms"
    val verificationCode: String? = null,
    val createdAt: String
)

// 📊 حالة الاسترجاع
data class RecoveryState(
    val step: Int = 1,
    val email: String = "",
    val phone: String = "",
    val selectedMethod: String? = null,
    val recoveryCode: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val foundUser: UserAccount? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
    val codeAttempts: Int = 0,
    val maxAttempts: Int = 3
)

// 🔐 مدير استرجاع الحساب
class AccountRecoveryManager {
    private val _recoveryState = MutableStateFlow(RecoveryState())
    val recoveryState: StateFlow<RecoveryState> = _recoveryState.asStateFlow()

    // قاعدة بيانات وهمية
    private val mockUsers = listOf(
        UserAccount("USER_001", "ahmed@business.com", "774997589", "أحمد علي الأهدل", "2023-01-01"),
        UserAccount("USER_002", "fatima@retail.com", "774112233", "فاطمة محمد العمري", "2023-03-15"),
        UserAccount("USER_003", "mahmoud@store.com", "774334455", "محمود يوسف الحاج", "2023-06-01")
    )

    // 🔍 البحث عن المستخدم
    suspend fun searchUser(email: String, phone: String) {
        _recoveryState.value = _recoveryState.value.copy(isLoading = true, error = null)
        delay(1000)

        val user = mockUsers.find { 
            it.email == email || it.phone.endsWith(phone.takeLast(9))
        }

        if (user != null) {
            _recoveryState.value = _recoveryState.value.copy(
                isLoading = false,
                foundUser = user,
                step = 2,
                email = email,
                phone = phone
            )
        } else {
            _recoveryState.value = _recoveryState.value.copy(
                isLoading = false,
                error = "لم يتم العثور على حساب برقم البريد أو الجوال المدخل"
            )
        }
    }

    // 📲 تحديد طريقة الاسترجاع
    suspend fun selectRecoveryMethod(method: String) {
        _recoveryState.value = _recoveryState.value.copy(
            selectedMethod = method,
            step = 3,
            isLoading = true
        )
        delay(800)

        // محاكاة إرسال الرمز
        val generatedCode = (100000..999999).random().toString()

        println("📧/📱 تم إرسال الرمز: $generatedCode إلى $method")

        _recoveryState.value = _recoveryState.value.copy(
            isLoading = false,
            successMessage = "تم إرسال رمز التحقق إلى ${if (method == "email") "بريدك الإلكتروني" else "رقم جوالك"}",
            recoveryCode = ""
        )
    }

    // ✅ التحقق من الرمز
    suspend fun verifyRecoveryCode(enteredCode: String): Boolean {
        _recoveryState.value = _recoveryState.value.copy(isLoading = true)
        delay(600)

        val currentAttempts = _recoveryState.value.codeAttempts + 1

        if (currentAttempts >= _recoveryState.value.maxAttempts) {
            _recoveryState.value = _recoveryState.value.copy(
                isLoading = false,
                error = "تم تجاوز عدد محاولات التحقق. حاول لاحقاً.",
                codeAttempts = currentAttempts
            )
            return false
        }

        // محاكاة: أي رمز من 6 أرقام صحيح (في تطبيق حقيقي: مقارنة مع الرمز المحفوظ)
        val isCorrect = enteredCode.length == 6 && enteredCode.all { it.isDigit() }

        if (isCorrect) {
            _recoveryState.value = _recoveryState.value.copy(
                isLoading = false,
                step = 4,
                successMessage = null
            )
            return true
        } else {
            _recoveryState.value = _recoveryState.value.copy(
                isLoading = false,
                error = "الرمز غير صحيح. تحقق من الرمز المُرسل إليك.",
                codeAttempts = currentAttempts
            )
            return false
        }
    }

    // 🔑 تعيين كلمة مرور جديدة
    suspend fun resetPassword(newPassword: String): Boolean {
        // التحقق من صحة كلمة المرور
        when {
            newPassword.length < 8 -> {
                _recoveryState.value = _recoveryState.value.copy(
                    error = "كلمة المرور يجب أن تكون 8 أحرف على الأقل"
                )
                return false
            }
            !newPassword.any { it.isUpperCase() } -> {
                _recoveryState.value = _recoveryState.value.copy(
                    error = "كلمة المرور يجب أن تحتوي على حرف كبير"
                )
                return false
            }
            !newPassword.any { it.isDigit() } -> {
                _recoveryState.value = _recoveryState.value.copy(
                    error = "كلمة المرور يجب أن تحتوي على رقم"
                )
                return false
            }
        }

        _recoveryState.value = _recoveryState.value.copy(isLoading = true)
        delay(1000)

        // في تطبيق حقيقي: تحديث Firebase Auth
        _recoveryState.value = _recoveryState.value.copy(
            isLoading = false,
            step = 5,
            successMessage = "تم استرجاع حسابك بنجاح! يمكنك الآن تسجيل الدخول بكلمة المرور الجديدة."
        )
        return true
    }

    // 🔄 إعادة تعيين
    fun reset() {
        _recoveryState.value = RecoveryState()
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun AccountRecoveryScreen(manager: AccountRecoveryManager = remember { AccountRecoveryManager() }) {
    val state by manager.recoveryState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ✅ الرأس
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🔐 استرجاع الحساب",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ مؤشر الخطوات
        StepIndicator(state.step)

        Spacer(modifier = Modifier.height(24.dp))

        // ✅ محتوى حسب الخطوة
        when (state.step) {
            1 -> Step1SearchUser(manager, state)
            2 -> Step2SelectMethod(manager, state)
            3 -> Step3VerifyCode(manager, state)
            4 -> Step4NewPassword(manager, state)
            5 -> Step5Success(state, manager)
        }
    }
}

@Composable
fun StepIndicator(currentStep: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(5) { stepIndex ->
            val stepNumber = stepIndex + 1
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = when {
                        stepNumber < currentStep -> MaterialTheme.colorScheme.primary
                        stepNumber == currentStep -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (stepNumber < currentStep) {
                            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text(stepNumber.toString(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    when (stepNumber) {
                        1 -> "البحث"
                        2 -> "الطريقة"
                        3 -> "التحقق"
                        4 -> "كلمة المرور"
                        else -> "نجح"
                    },
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun Step1SearchUser(manager: AccountRecoveryManager, state: RecoveryState) {
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("ابحث عن حسابك", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 16.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("البريد الإلكتروني") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            leadingIcon = { Icon(Icons.Default.Email, null) }
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("رقم الجوال (آخر 9 أرقام)") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            leadingIcon = { Icon(Icons.Default.Phone, null) }
        )

        if (state.error != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(state.error!!, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                }
            }
        }

        Button(
            onClick = { },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            enabled = email.isNotEmpty() || phone.isNotEmpty(),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("بحث", fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun Step2SelectMethod(manager: AccountRecoveryManager, state: RecoveryState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("اختر طريقة التحقق", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 16.dp))

        if (state.foundUser != null) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("الحساب المكتشف:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(state.foundUser!!.name, fontSize = 14.sp)
                    Text(state.foundUser!!.email, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ✅ خيار البريد الإلكتروني
        MethodCard(
            icon = Icons.Default.Email,
            title = "البريد الإلكتروني",
            description = "سنرسل رمز تحقق إلى بريدك",
            isSelected = state.selectedMethod == "email"
        ) {
            // في تطبيق حقيقي: LaunchedEffect
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ✅ خيار الرسائل النصية
        MethodCard(
            icon = Icons.Default.Sms,
            title = "الرسائل النصية",
            description = "سنرسل رمز تحقق إلى جوالك",
            isSelected = state.selectedMethod == "sms"
        ) {
            // في تطبيق حقيقي: LaunchedEffect
        }
    }
}

@Composable
fun MethodCard(
    icon: androidx.compose.material.icons.materialIcon.MaterialIcon,
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, null, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, fontWeight = FontWeight.Bold)
                    Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun Step3VerifyCode(manager: AccountRecoveryManager, state: RecoveryState) {
    var code by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("أدخل رمز التحقق", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
        Text("تم إرسال رمز من 6 أرقام إلى ${state.selectedMethod}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))

        OutlinedTextField(
            value = code,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
            label = { Text("رمز التحقق") },
            placeholder = { Text("000000") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            leadingIcon = { Icon(Icons.Default.VpnKey, null) }
        )

        Text(
            "المحاولات المتبقية: ${state.maxAttempts - state.codeAttempts}",
            fontSize = 12.sp,
            color = if (state.codeAttempts > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (state.error != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(state.error!!, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
            }
        }

        Button(
            onClick = { },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            enabled = code.length == 6 && !state.isLoading
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("تحقق", fontSize = 16.sp)
            }
        }

        TextButton(onClick = { }, modifier = Modifier.align(Alignment.End).padding(top = 12.dp)) {
            Text("أعد إرسال الرمز")
        }
    }
}

@Composable
fun Step4NewPassword(manager: AccountRecoveryManager, state: RecoveryState) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("عيّن كلمة مرور جديدة", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 16.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("كلمة المرور الجديدة") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            leadingIcon = { Icon(Icons.Default.Lock, null) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(if (showPassword) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
        )

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text("تأكيد كلمة المرور") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            leadingIcon = { Icon(Icons.Default.Lock, null) },
            visualTransformation = PasswordVisualTransformation()
        )

        // متطلبات كلمة المرور
        Column(modifier = Modifier.padding(12.dp)) {
            RequirementItem("8 أحرف على الأقل", password.length >= 8)
            RequirementItem("حرف كبير واحد على الأقل", password.any { it.isUpperCase() })
            RequirementItem("رقم واحد على الأقل", password.any { it.isDigit() })
            RequirementItem("كلمات المرور متطابقة", password == confirmPassword && password.isNotEmpty())
        }

        if (state.error != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(state.error!!, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
            }
        }

        Button(
            onClick = { },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            enabled = password == confirmPassword && password.length >= 8 && !state.isLoading
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("تعيين كلمة المرور", fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun Step5Success(state: RecoveryState, manager: AccountRecoveryManager) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.CheckCircle,
            null,
            modifier = Modifier
                .size(64.dp)
                .padding(bottom = 24.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Text(
            "تم استرجاع حسابك بنجاح!",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        Text(
            state.successMessage ?: "يمكنك الآن تسجيل الدخول باستخدام كلمة المرور الجديدة",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        Button(
            onClick = { manager.reset() },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("العودة للدخول", fontSize = 16.sp)
        }
    }
}

@Composable
fun RequirementItem(requirement: String, isMet: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (isMet) Icons.Default.CheckCircle else Icons.Default.Cancel,
            null,
            modifier = Modifier.size(16.dp),
            tint = if (isMet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(requirement, fontSize = 11.sp, color = if (isMet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
