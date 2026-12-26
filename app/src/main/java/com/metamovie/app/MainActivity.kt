package com.metamovie.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090811)
private val Panel = Color(0xFF171422)
private val Purple = Color(0xFFB32CFF)
private val Muted = Color(0xFFAAA5B8)
data class Film(val title: String, val kind: String, val year: String, val genre: String, val description: String)
private val samples = listOf(
 Film("شهر خاموش","فیلم","۲۰۲۶","درام","داستانی رازآلود در شهری که هیچ‌کس حقیقت را به یاد نمی‌آورد."),
 Film("آخرین مدار","فیلم","۲۰۲۵","علمی‌تخیلی","سفری پرمخاطره به مرزهای ناشناخته فضا."),
 Film("سایه‌ها","سریال","۲۰۲۶","معمایی","پرونده‌ای تازه در هر قسمت و رازی بزرگ در پس همه آن‌ها."),
 Film("خط پایان","سریال","۲۰۲۴","اکشن","رقابتی نفس‌گیر برای رسیدن به حقیقت.")
)
class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MetaMovieApp() } }
}
@Composable fun MetaMovieApp() {
 var selected by remember { mutableStateOf("همه") }; var query by remember { mutableStateOf("") }; var tab by remember { mutableIntStateOf(0) }; var chosen by remember { mutableStateOf<Film?>(null) }
 val categories=listOf("همه","فیلم","سریال","اکشن","درام","معمایی")
 val filtered=samples.filter { (selected=="همه" || it.kind==selected || it.genre==selected) && (query.isBlank() || it.title.contains(query) || it.genre.contains(query)) }
 MaterialTheme(colorScheme=darkColorScheme(background=Night,surface=Panel,primary=Purple,onBackground=Color.White,onSurface=Color.White)) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
   Surface(Modifier.fillMaxSize(),color=Night) {
    if(chosen!=null) DetailScreen(chosen!!){chosen=null} else Column(Modifier.fillMaxSize()) {
     Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=18.dp),verticalAlignment=Alignment.CenterVertically) {
      Column(Modifier.weight(1f)){Text("MetaMovie",fontSize=27.sp,fontWeight=FontWeight.Black,color=Color.White);Text("دنیای فیلم و سریال",color=Muted,fontSize=12.sp)}
      Text("M",color=Purple,fontSize=28.sp,fontWeight=FontWeight.Black)
     }
     Box(Modifier.fillMaxWidth().padding(horizontal=16.dp).height(168.dp).background(Brush.linearGradient(listOf(Color(0xFF35105A),Panel,Color(0xFF08070D))),RoundedCornerShape(22.dp)).padding(18.dp)) {
      Column(Modifier.align(Alignment.CenterStart)){Text("تماشای بی‌وقفه",color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold);Text("فیلم‌ها و سریال‌های مورد علاقه‌ات",color=Color(0xFFD8C9E8),fontSize=13.sp);Spacer(Modifier.height(12.dp));Text("آرشیو آپرا به‌زودی",color=Purple,fontWeight=FontWeight.Bold,fontSize=12.sp)}
     }
     OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp),placeholder={Text("جست‌وجوی فیلم یا سریال...",color=Muted)},leadingIcon={Icon(Icons.Default.Search,null,tint=Purple)},singleLine=true,shape=RoundedCornerShape(16.dp),colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Purple,unfocusedBorderColor=Color(0xFF383244),focusedTextColor=Color.White,unfocusedTextColor=Color.White))
     Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){categories.forEach{c->FilterChip(selected=selected==c,onClick={selected=c},label={Text(c)})}}
     Text("پیشنهاد MetaMovie",Modifier.padding(start=20.dp,top=18.dp,bottom=10.dp),fontSize=18.sp,fontWeight=FontWeight.Bold)
     LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=16.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
      items(filtered){film->FilmRow(film){chosen=film}}
      if(filtered.isEmpty()) item{Text("موردی پیدا نشد",color=Muted,modifier=Modifier.padding(24.dp))}
     }
     NavigationBar(containerColor=Panel){
      NavigationBarItem(selected=tab==0,onClick={tab=0},icon={Icon(Icons.Default.Home,null)},label={Text("خانه")})
      NavigationBarItem(selected=tab==1,onClick={tab=1;selected="سریال"},icon={Icon(Icons.Default.Tv,null)},label={Text("سریال‌ها")})
      NavigationBarItem(selected=tab==2,onClick={tab=2},icon={Icon(Icons.Default.FavoriteBorder,null)},label={Text("علاقه‌مندی")})
     }
    }
   }
  }
 }
}
@Composable private fun FilmRow(film:Film,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(18.dp)).clickable{onClick()}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
  Box(Modifier.size(width=82.dp,height=108.dp).background(Brush.linearGradient(listOf(Color(0xFF5C267B),Panel)),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text("▶",color=Color.White,fontSize=28.sp)}
  Spacer(Modifier.width(14.dp));Column(Modifier.weight(1f)){Text(film.title,color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Bold);Text("${film.kind} • ${film.year} • ${film.genre}",color=Purple,fontSize=12.sp);Spacer(Modifier.height(7.dp));Text(film.description,color=Muted,fontSize=12.sp,maxLines=2)}
 }
}
@Composable private fun DetailScreen(film:Film,onBack:()->Unit){
 Column(Modifier.fillMaxSize().padding(20.dp)){
  Text("‹  بازگشت",color=Purple,modifier=Modifier.clickable{onBack()}.padding(vertical=10.dp));Spacer(Modifier.height(22.dp))
  Box(Modifier.fillMaxWidth().height(260.dp).background(Brush.linearGradient(listOf(Color(0xFF62218A),Panel)),RoundedCornerShape(24.dp)),contentAlignment=Alignment.Center){Text("▶",color=Color.White,fontSize=64.sp)}
  Spacer(Modifier.height(22.dp));Text(film.title,color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold);Text("${film.kind} • ${film.year} • ${film.genre}",color=Purple);Spacer(Modifier.height(12.dp));Text(film.description,color=Muted,fontSize=15.sp);Spacer(Modifier.height(24.dp))
  Button(onClick={},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Purple)){Text("پخش آنلاین (پس از اتصال سرویس)")}
  Text("اطلاعات این نسخه نمایشی است؛ پخش واقعی پس از اتصال API آپرا فعال می‌شود.",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=12.dp))
 }
}
