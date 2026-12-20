package com.oyo.business.branches

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// 🏪 نموذج الفرع
data class Branch(
    val branchId: String,
    val name: String,
    val location: String,
    val manager: String,
    val staff: Int,
    val totalSales: Double,
    val inventory: Int,
    val createdDate: String,
    val isActive: Boolean = true
)

// 👤 نموذج الموظف
data class Employee(
    val employeeId: String,
    val name: String,
    val position: String, // "مدير", "بائع", "أمين مخزن"
    val phone: String,
    val joinDate: String,
    val salary: Double,
    val permissions: EmployeePermissions
)

// 🔐 نموذج الصلاحيات (8 صلاحيات محددة)
data class EmployeePermissions(
    val viewSales: Boolean = false,
    val processPayments: Boolean = false,
    val viewInventory: Boolean = false,
    val modifyInventory: Boolean = false,
    val viewFinancials: Boolean = false,
    val approveRefunds: Boolean = false,
    val manageEmployees: Boolean = false,
    val viewAllBranches: Boolean = false,
    val maxTransactionAmount: Double = 0.0
)

// 📊 تقرير الفرع
data class BranchReport(
    val reportId: String,
    val branchId: String,
    val date: String,
    val totalSales: Double,
    val totalExpenses: Double,
    val profit: Double,
    val itemsSold: Int,
    val customers: Int
)

// 📝 سجل الصلاحيات
data class PermissionLog(
    val logId: String,
    val employeeId: String,
    val action: String,
    val oldValue: String,
    val newValue: String,
    val timestamp: String
)

// 🏢 حالة إدارة الفروع
data class BranchManagementState(
    val branches: List<Branch> = emptyList(),
    val selectedBranch: Branch? = null,
    val employees: List<Employee> = emptyList(),
    val selectedEmployee: Employee? = null,
    val permissionLogs: List<PermissionLog> = emptyList(),
    val reports: List<BranchReport> = emptyList()
)

// 🏢 نظام إدارة الفروع
class BranchManagementSystem {
    private val _managementState = MutableStateFlow(BranchManagementState())
    val managementState: StateFlow<BranchManagementState> = _managementState.asStateFlow()

    private val mockBranches = listOf(
        Branch(
            branchId = "BRANCH_001",
            name = "فرع صنعاء الرئيسي",
            location = "صنعاء - الشيخ عثمان",
            manager = "أحمد علي الأهدل",
            staff = 8,
            totalSales = 150000.0,
            inventory = 450,
            createdDate = "2023-01-01"
        ),
        Branch(
            branchId = "BRANCH_002",
            name = "فرع جيهان",
            location = "صنعاء - جيهان",
            manager = "فاطمة محمد العمري",
            staff = 5,
            totalSales = 95000.0,
            inventory = 280,
            createdDate = "2023-03-15"
        ),
        Branch(
            branchId = "BRANCH_003",
            name = "فرع الوحدة",
            location = "صنعاء - الوحدة",
            manager = "محمود يوسف الحاج",
            staff = 6,
            totalSales = 120000.0,
            inventory = 350,
            createdDate = "2023-06-01"
        )
    )

    private val mockEmployees = listOf(
        Employee(
            employeeId = "EMP_001",
            name = "أحمد علي الأهدل",
            position = "مدير",
            phone = "+967774997589",
            joinDate = "2023-01-01",
            salary = 15000.0,
            permissions = EmployeePermissions(
                viewSales = true,
                processPayments = true,
                viewInventory = true,
                modifyInventory = true,
                viewFinancials = true,
                approveRefunds = true,
                manageEmployees = true,
                viewAllBranches = true,
                maxTransactionAmount = 100000.0
            )
        ),
        Employee(
            employeeId = "EMP_002",
            name = "علي محمد الحاج",
            position = "بائع",
            phone = "+967774112233",
            joinDate = "2023-02-15",
            salary = 8000.0,
            permissions = EmployeePermissions(
                viewSales = true,
                processPayments = true,
                viewInventory = true,
                modifyInventory = false,
                viewFinancials = false,
                approveRefunds = false,
                manageEmployees = false,
                viewAllBranches = false,
                maxTransactionAmount = 50000.0
            )
        ),
        Employee(
            employeeId = "EMP_003",
            name = "نور علي السقاف",
            position = "أمين مخزن",
            phone = "+967774334455",
            joinDate = "2023-03-10",
            salary = 7000.0,
            permissions = EmployeePermissions(
                viewSales = false,
                processPayments = false,
                viewInventory = true,
                modifyInventory = true,
                viewFinancials = false,
                approveRefunds = false,
                manageEmployees = false,
                viewAllBranches = false,
                maxTransactionAmount = 10000.0
            )
        )
    )

    init {
        _managementState.value = _managementState.value.copy(
            branches = mockBranches,
            employees = mockEmployees,
            selectedBranch = mockBranches.firstOrNull()
        )
    }

    fun selectBranch(branch: Branch) {
        _managementState.value = _managementState.value.copy(selectedBranch = branch)
    }

    fun selectEmployee(employee: Employee) {
        _managementState.value = _managementState.value.copy(selectedEmployee = employee)
    }

    fun updateEmployeePermission(employeeId: String, permissionType: String, newValue: Boolean) {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val timestamp = LocalDateTime.now().format(formatter)

        val log = PermissionLog(
            logId = "LOG_${System.currentTimeMillis()}",
            employeeId = employeeId,
            action = "تعديل صلاحية",
            oldValue = "خطأ",
            newValue = "صحيح",
            timestamp = timestamp
        )

        val newLogs = _managementState.value.permissionLogs + log
        _managementState.value = _managementState.value.copy(permissionLogs = newLogs)
    }

    fun getBranchReport(branchId: String): BranchReport? {
        return mockBranches.find { it.branchId == branchId }?.let {
            BranchReport(
                reportId = "REPORT_${System.currentTimeMillis()}",
                branchId = branchId,
                date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")),
                totalSales = it.totalSales,
                totalExpenses = it.totalSales * 0.3,
                profit = it.totalSales * 0.7,
                itemsSold = (it.totalSales / 100).toInt(),
                customers = 150
            )
        }
    }
}

// 🎨 الواجهة الرئيسية
@Composable
fun BranchManagementScreen(manager: BranchManagementSystem = remember { BranchManagementSystem() }) {
    val state by manager.managementState.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                Icons.Default.Domain,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "🏢 إدارة الفروع",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ✅ تبويبات
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("الفروع") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("الموظفون") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("التقارير") }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ✅ محتوى التبويبات
        when (selectedTab) {
            0 -> BranchesTab(manager, state)
            1 -> EmployeesTab(manager, state)
            2 -> ReportsTab(manager, state)
        }
    }
}

@Composable
fun BranchesTab(manager: BranchManagementSystem, state: BranchManagementState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.branches) { branch ->
            BranchCard(branch) {
                manager.selectBranch(branch)
            }
        }
    }
}

@Composable
fun BranchCard(branch: Branch, onSelect: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(branch.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(branch.location, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, null)
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BranchInfoItem("👤 مدير", branch.manager)
                BranchInfoItem("👥 موظفين", branch.staff.toString())
                BranchInfoItem("💰 مبيعات", "${branch.totalSales.toInt()} ريال")
            }
        }
    }
}

@Composable
fun BranchInfoItem(label: String, value: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

@Composable
fun EmployeesTab(manager: BranchManagementSystem, state: BranchManagementState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.employees) { employee ->
            EmployeeCard(employee) {
                manager.selectEmployee(employee)
            }
        }
    }
}

@Composable
fun EmployeeCard(employee: Employee, onSelect: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(employee.name, fontWeight = FontWeight.Bold)
                    Text("${employee.position} • ${employee.phone}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, null)
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            // ✅ عرض الصلاحيات
            Column {
                Text("الصلاحيات:", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                
                PermissionBadge("👁️ عرض المبيعات", employee.permissions.viewSales)
                PermissionBadge("💳 معالجة الدفع", employee.permissions.processPayments)
                PermissionBadge("📦 عرض المخزون", employee.permissions.viewInventory)
                PermissionBadge("✏️ تعديل المخزون", employee.permissions.modifyInventory)
                PermissionBadge("💰 عرض المالية", employee.permissions.viewFinancials)
                PermissionBadge("✅ قبول الاسترجاع", employee.permissions.approveRefunds)
                PermissionBadge("👥 إدارة الموظفين", employee.permissions.manageEmployees)
                PermissionBadge("🌐 عرض كل الفروع", employee.permissions.viewAllBranches)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("الحد الأقصى للمعاملة:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${employee.permissions.maxTransactionAmount.toInt()} ريال", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun PermissionBadge(label: String, isGranted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (isGranted) Icons.Default.CheckCircle else Icons.Default.Cancel,
            null,
            modifier = Modifier.size(16.dp),
            tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, fontSize = 11.sp)
    }
}

@Composable
fun ReportsTab(manager: BranchManagementSystem, state: BranchManagementState) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.branches) { branch ->
            val report = manager.getBranchReport(branch.branchId)
            if (report != null) {
                ReportCard(report)
            }
        }
    }
}

@Composable
fun ReportCard(report: BranchReport) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("التقرير: ${report.date}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportStat("المبيعات", "${report.totalSales.toInt()} ريال", Modifier.weight(1f))
                ReportStat("الربح", "${report.profit.toInt()} ريال", Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                ReportStat("المبيعات", report.itemsSold.toString(), Modifier.weight(1f))
                ReportStat("العملاء", report.customers.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ReportStat(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
