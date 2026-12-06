package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.ChipColor
import com.ksk.quicksearch.ui.theme.KakaoColor
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub

/**
 * v1.2.2: 검색창 위 세로 버튼 줄에 쓰는 **원형 라인 버튼**.
 *
 * 배경을 채우지 않고 1.5dp 원형 외곽선만 두르며, 안쪽 아이콘도 같은 포인트 색([color])으로 그립니다.
 * 검색어 유무와 상관없이 이 모양과 색이 그대로 유지됩니다.
 *
 * @param iconRes 안쪽에 그릴 아이콘. [dots]가 true면 쓰지 않습니다.
 * @param dots 가운데에 점 3개(`···`)를 그립니다(더보기·접기 버튼).
 * @param letter 아이콘 대신 그릴 글자(여울 `여`, 솔이 `솔`, 감지된 앱 첫 글자).
 * @param sizeDp 버튼 지름(v1.2.3: 10개까지 쌓을 수 있게 기본 34dp).
 */
@Composable
fun CircleLineButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    iconRes: Int? = null,
    dots: Boolean = false,
    letter: String? = null,
    sizeDp: Int = 34
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(width = 1.5.dp, color = color, shape = CircleShape)
            .clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (dots) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        } else if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
        } else if (!letter.isNullOrBlank()) {
            Text(
                text = letter,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = color
            )
        }
    }
}

@Composable
fun IconAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    tint: Color = TextSub,
    boxSize: Int = 36,
    iconSize: Int = 20
) {
    Box(
        modifier = Modifier
            .size(boxSize.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize.dp)
        )
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardColor)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // v1.2.0: 돋보기 아이콘을 기존 17dp 에서 5dp 키운 22dp 로.
        Icon(
            painter = painterResource(id = R.drawable.ic_search),
            contentDescription = null,
            tint = AccentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            // v1.2.0: 빈 검색창 안내 문구('무엇이든 검색')를 없앴습니다.
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextMain),
                singleLine = true,
                cursorBrush = SolidColor(AccentColor),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() })
            )
        }
        if (value.isNotEmpty()) {
            IconAction(
                iconRes = R.drawable.ic_close,
                label = "지우기",
                onClick = { onValueChange("") },
                tint = TextSub,
                boxSize = 28,
                iconSize = 16
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, total: Int, kind: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 5.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (kind != null) {
            Icon(
                painter = painterResource(id = kindIcon(kind)),
                contentDescription = Kind.label(kind),
                tint = AccentColor,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Text("•", style = MaterialTheme.typography.titleMedium, color = AccentColor)
        }
        Spacer(Modifier.width(5.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = AccentColor)
        Spacer(Modifier.width(6.dp))
        Text(
            "${Formatters.count(total)}건",
            style = MaterialTheme.typography.labelSmall,
            color = TextSub
        )
    }
}

/** 결과 종류를 한눈에 구분하는 아이콘. */
fun kindIcon(kind: String): Int = when (kind) {
    Kind.APP -> R.drawable.ic_app
    Kind.NOTION -> R.drawable.ic_notion
    Kind.DRIVE -> R.drawable.ic_drive
    Kind.BOOKMARK -> R.drawable.ic_bookmark
    Kind.CONTACT -> R.drawable.ic_contact
    Kind.FILE -> R.drawable.ic_file
    Kind.SMS -> R.drawable.ic_sms
    Kind.CALL -> R.drawable.ic_call
    Kind.PHONE_SECTION -> R.drawable.ic_phone
    else -> R.drawable.ic_search
}

@Composable
fun KindMark(kind: String) {
    Box(
        modifier = Modifier
            .size(27.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ChipColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = kindIcon(kind)),
            contentDescription = Kind.label(kind),
            tint = if (kind == Kind.NOTION || kind == Kind.BOOKMARK) AccentColor else TextSub,
            modifier = Modifier.size(15.dp)
        )
    }
}

private fun metaLine(hit: Hit): String {
    val parts = ArrayList<String>(3)
    if (hit.subtitle.isNotBlank()) parts.add(hit.subtitle)
    if (hit.modified > 0L) parts.add(Formatters.relativeTime(hit.modified))
    if (hit.searchCount > 0) parts.add("조회 ${hit.searchCount}")
    return parts.joinToString(" · ")
}

@Composable
fun HitCard(
    hit: Hit,
    onClick: () -> Unit,
    onCall: (() -> Unit)? = null,
    onSms: (() -> Unit)? = null,
    onKakao: (() -> Unit)? = null,
    showOpenIcon: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardColor)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KindMark(hit.kind)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = hit.title.ifBlank { "(제목 없음)" },
                style = MaterialTheme.typography.titleMedium,
                color = TextMain,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = metaLine(hit)
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onCall != null) {
            IconAction(R.drawable.ic_phone, "전화 걸기", onCall, tint = AccentColor, boxSize = 30, iconSize = 16)
        }
        if (onSms != null) {
            IconAction(R.drawable.ic_sms, "문자 보내기", onSms, tint = AccentColor, boxSize = 30, iconSize = 16)
        }
        if (onKakao != null) {
            IconAction(R.drawable.ic_kakao, "카카오톡 열기", onKakao, tint = KakaoColor, boxSize = 30, iconSize = 17)
        }
        if (onCall == null && onSms == null && showOpenIcon) {
            IconAction(R.drawable.ic_open, "열기", onClick, tint = TextSub, boxSize = 30, iconSize = 14)
        }
    }
}

@Composable
fun SeeAllPill(label: String, accent: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(if (accent) AccentColor else ChipColor)
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (accent) Color.White else TextMain
        )
    }
}

@Composable
fun StatusChip(text: String, onClick: (() -> Unit)? = null) {
    val action = onClick
    val base = Modifier
        .clip(RoundedCornerShape(50))
        .background(ChipColor)
    val modifier = if (action != null) {
        base.clickable { action() }.padding(horizontal = 14.dp, vertical = 8.dp)
    } else {
        base.padding(horizontal = 14.dp, vertical = 8.dp)
    }
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = TextMain, modifier = modifier)
}

@Composable
fun SettingCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardColor)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = AccentColor)
        content()
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = TextSub)
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    password: Boolean = true,
    singleLine: Boolean = true
) {
    FieldLabel(label)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ChipColor)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSub)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextMain),
            singleLine = singleLine,
            cursorBrush = SolidColor(AccentColor),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
        )
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) AccentColor else ChipColor)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else TextSub)
    }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipColor)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) TextMain else TextSub)
    }
}
