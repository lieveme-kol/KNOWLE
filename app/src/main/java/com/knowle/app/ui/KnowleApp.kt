package com.knowle.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*

private data class Destination(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
private val destinations = listOf(
    Destination("home","Главная",Icons.Outlined.Home),
    Destination("library","Библиотека",Icons.Outlined.Book),
    Destination("review","Повторение",Icons.Outlined.Replay),
    Destination("plan","План",Icons.Outlined.CalendarMonth),
    Destination("progress","Прогресс",Icons.Outlined.Insights)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowleApp(onPaletteChange: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val label = destinations.firstOrNull { it.route == route }?.label ?: "KNOWLE"
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("KNOWLE", fontWeight=FontWeight.Bold); Text(label, style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant) } },
                actions = { IconButton(onClick=onPaletteChange) { Icon(Icons.Outlined.Palette, contentDescription="Сменить тему") } }
            )
        },
        bottomBar = {
            NavigationBar {
                destinations.forEach { item ->
                    NavigationBarItem(
                        selected=route==item.route,
                        onClick={ nav.navigate(item.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState=true }
                            launchSingleTop=true
                            restoreState=true
                        } },
                        icon={ Icon(item.icon, contentDescription=item.label) },
                        label={ Text(item.label, maxLines=1) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(navController=nav, startDestination="home", modifier=Modifier.padding(padding)) {
            composable("home") { HomeScreen { nav.navigate("library") } }
            composable("library") { InfoScreen("Библиотека","Здесь будут храниться импортированные книги и созданные курсы.","Импорт FB2 появится в следующем спринте.") }
            composable("review") { InfoScreen("Повторение","Lee будет подбирать задания по темам, которые пора повторить.","Интервальное повторение подключим после учебного движка.") }
            composable("plan") { InfoScreen("План обучения","Персональное расписание занятий, повторений и экзаменов.","Планировщик появится в следующих спринтах.") }
            composable("progress") { InfoScreen("Твой прогресс","Прохождение, усвоение и актуальность знаний.","Статистика появится вместе с системой оценки.") }
        }
    }
}

@Composable
private fun HomeScreen(openLibrary: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("Привет! Я Lee", style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
                Text("Будем превращать знания в то, что действительно остаётся в памяти.", style=MaterialTheme.typography.bodyLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(onClick=openLibrary, shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription=null, tint=MaterialTheme.colorScheme.onPrimaryContainer, modifier=Modifier.size(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Начни с первой книги", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.SemiBold, color=MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Импортируй материал, а я помогу построить учебный курс.", color=MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        item {
            Text("Твой учебный день", style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                MetricCard("Повторение","0","заданий",Modifier.weight(1f))
                MetricCard("Занятия","0","минут",Modifier.weight(1f))
            }
        }
        item {
            Card(shape=RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Активные курсы", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.SemiBold)
                    Text("Пока нет курсов. Первая книга положит этому конец.", color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title:String,value:String,subtitle:String,modifier:Modifier=Modifier) {
    Card(modifier=modifier, shape=RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title, style=MaterialTheme.typography.labelLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
            Text(subtitle, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoScreen(title:String,description:String,status:String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement=Arrangement.Center) {
        Text(title, style=MaterialTheme.typography.headlineMedium, fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(description, style=MaterialTheme.typography.bodyLarge, color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        Surface(shape=RoundedCornerShape(18.dp), color=MaterialTheme.colorScheme.surfaceVariant) {
            Text(status, Modifier.padding(18.dp), color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
