package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopsListScreen(
    onBack: () -> Unit,
    onOpenStop: (String) -> Unit
) {
    val stops = remember {
        listOf(
            BusStop("1", "Aydın Otogar", 37.8500, 27.8300),
            BusStop("2", "Efeler Belediyesi", 37.8444, 27.8458),
            BusStop("3", "Aydın Üniversitesi", 37.8350, 27.8500),
            BusStop("4", "Aydın Devlet Hastanesi", 37.8400, 27.8400),
            BusStop("5", "Aydın Merkez Camii", 37.8444, 27.8458),
            BusStop("6", "Efeler Pazarı", 37.8480, 27.8480),
            BusStop("7", "Aydın Tren Garı", 37.8380, 27.8380),
            BusStop("8", "Aydın Şehir Stadı", 37.8520, 27.8520)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Durak Listesi",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack)
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(stops) { stop ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, RoundedCornerShape(20.dp))
                        .clickable { onOpenStop(stop.id) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BusTrackerColors.locationIconGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    stop.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1e293b)
                                )
                                Text(
                                    "${String.format("%.4f", stop.latitude)}, ${String.format("%.4f", stop.longitude)}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748b)
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF94a3b8)
                        )
                    }
                }
            }
        }
    }
}


