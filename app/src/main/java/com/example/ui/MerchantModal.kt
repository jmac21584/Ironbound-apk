package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GearItem
import com.example.data.ItemSlot
import com.example.game.DungeonNpc
import com.example.game.NpcGenerator
import com.example.game.NpcKind
import com.example.ui.theme.BalanceGold
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronElevated
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.TorchAmber
import kotlin.math.roundToInt

@Composable
fun MerchantModal(
    npc: DungeonNpc,
    shards: Int,
    playerItems: List<GearItem>,
    playerStr: Int,
    playerAgi: Int,
    playerEnd: Int,
    onBuy: (String) -> Unit,
    onSell: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = BUY, 1 = SELL
    val accent = Color(npc.kind.accentArgb)
    val sellableItems = remember(playerItems) {
        playerItems.sortedWith(compareBy<GearItem> { it.isEquipped }.thenByDescending { it.rarity.ordinal })
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB80A0807))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(14.dp),
            color = IronSurface,
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (npc.kind == NpcKind.TRADER) Icons.Filled.Storefront else Icons.Filled.LocalDrink,
                                contentDescription = npc.kind.label,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = npc.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = ParchmentBone,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = npc.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = IronElevated,
                        border = BorderStroke(1.dp, BalanceGold.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "$shards Shards",
                            style = MaterialTheme.typography.labelMedium,
                            color = BalanceGold,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("merchant_close_button")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close shop",
                            tint = MutedAsh
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = npc.greeting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedAsh,
                    fontStyle = FontStyle.Italic
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MerchantTabButton(
                        label = "BUY (${npc.stock.size})",
                        icon = Icons.Filled.ShoppingBag,
                        selected = selectedTab == 0,
                        accent = accent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merchant_tab_buy"),
                        onClick = { selectedTab = 0 }
                    )
                    MerchantTabButton(
                        label = "SELL (${playerItems.count { !it.isEquipped }})",
                        icon = Icons.Filled.Sell,
                        selected = selectedTab == 1,
                        accent = BalanceGold,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merchant_tab_sell"),
                        onClick = { selectedTab = 1 }
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (selectedTab == 0) {
                    if (npc.stock.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sold out! Check back on another floor.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedAsh
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(npc.stock, key = { it.id }) { item ->
                                val price = npc.stockPrices[item.id] ?: 12
                                val canAfford = shards >= price && playerItems.size < 18
                                MerchantItemRow(
                                    item = item,
                                    priceLabel = "$price",
                                    buttonText = if (playerItems.size >= 18) "FULL" else "BUY",
                                    enabled = canAfford,
                                    buttonColor = accent,
                                    playerStr = playerStr,
                                    playerAgi = playerAgi,
                                    playerEnd = playerEnd,
                                    onAction = { onBuy(item.id) }
                                )
                            }
                        }
                    }
                } else {
                    if (sellableItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Your pack is empty.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedAsh
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(sellableItems, key = { it.id }) { item ->
                                val sellPrice = NpcGenerator.computeSellPrice(item, npc)
                                MerchantItemRow(
                                    item = item,
                                    priceLabel = "+$sellPrice",
                                    buttonText = if (item.isEquipped) "EQUIPPED" else "SELL",
                                    enabled = !item.isEquipped,
                                    buttonColor = BalanceGold,
                                    playerStr = playerStr,
                                    playerAgi = playerAgi,
                                    playerEnd = playerEnd,
                                    onAction = { onSell(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else IronElevated,
        border = BorderStroke(1.2.dp, if (selected) accent else IronBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else MutedAsh, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else ParchmentBone,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MerchantItemRow(
    item: GearItem,
    priceLabel: String,
    buttonText: String,
    enabled: Boolean,
    buttonColor: Color,
    playerStr: Int,
    playerAgi: Int,
    playerEnd: Int,
    onAction: () -> Unit
) {
    val meetsReqs = item.meetsRequirements(playerStr, playerAgi, playerEnd)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IronElevated,
        border = BorderStroke(1.dp, item.rarity.color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GearItemThumbnail(item = item, size = 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = item.rarity.color,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = when (item.slot) {
                    ItemSlot.CONSUMABLE -> item.consumableKind?.desc ?: "Supply"
                    ItemSlot.WEAPON -> "DMG ${item.totalOffense.roundToInt()} • ${item.rarity.label}" +
                        (if (item.enchantment.label.isNotBlank()) " • ${item.enchantment.label}" else "")
                    else -> "ARM ${(item.slashStat * 100).roundToInt()}% • ${item.rarity.label}" +
                        (if (item.enchantment.label.isNotBlank()) " • ${item.enchantment.label}" else "")
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedAsh,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.slot != ItemSlot.CONSUMABLE && !meetsReqs) {
                    Text(
                        text = "Needs STR ${item.reqStr} / AGI ${item.reqAgi} / END ${item.reqEnd}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TorchAmber
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$priceLabel Shards",
                    style = MaterialTheme.typography.labelSmall,
                    color = BalanceGold,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                if (enabled) {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonColor,
                            contentColor = CryptVoid
                        ),
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(buttonText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(buttonText, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
