package com.neondodge.game

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

class NeonGameView(context: Context) : View(context) {
    private enum class Mode { MENU, PLAYING, PAUSED, OVER }
    private data class Thing(var x: Float, var y: Float, var r: Float, var speed: Float, val crystal: Boolean)
    private val prefs = context.getSharedPreferences("neon_dodge", Context.MODE_PRIVATE)
    private var best = prefs.getInt("best", 0)
    private var mode = Mode.MENU
    private val things = mutableListOf<Thing>()
    private val stars = List(70) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 2f + .5f) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var playerX = .5f
    private var score = 0
    private var scoreProgress = 0f
    private var crystals = 0
    private var spawn = 0f
    private var last = 0L
    private var elapsed = 0f
    private var soundOn = true
    private var dragging = false
    private val cyan = Color.rgb(50, 230, 255)
    private val pink = Color.rgb(255, 55, 150)
    private val white = Color.rgb(235, 246, 255)
    private val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1800f, intArrayOf(Color.rgb(7,11,26), Color.rgb(13,10,35), Color.rgb(5,8,20)), null, Shader.TileMode.CLAMP) }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (mode == Mode.PLAYING) {
            val now = System.nanoTime()
            val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, .05f)
            last = now
            update(dt)
        }
        val w = width.toFloat(); val h = height.toFloat()
        c.drawRect(0f,0f,w,h,bg)
        stars.forEachIndexed { i,s ->
            paint.color = Color.argb((90 + 100*s[2]/2.5f).toInt().coerceIn(50,190), 125,205,255)
            c.drawCircle(s[0]*w, ((s[1]*h + elapsed*18*s[2]) % h), s[2], paint)
        }
        paint.shader = null
        drawGrid(c,w,h)
        when(mode) {
            Mode.MENU -> drawMenu(c,w,h)
            Mode.PLAYING, Mode.PAUSED, Mode.OVER -> {
                things.forEach { drawThing(c,it,w,h) }
                drawShip(c,playerX*w,h*.82f)
                drawHud(c,w)
                if(mode==Mode.PAUSED) drawOverlay(c,w,h,"PAUSED","Tap to continue","MENU")
                if(mode==Mode.OVER) drawOverlay(c,w,h,"RUN ENDED","Score  $score     Crystals  $crystals","TAP TO RETRY")
            }
        }
        if(mode==Mode.PLAYING) postInvalidateOnAnimation()
    }
    private fun drawGrid(c:Canvas,w:Float,h:Float) {
        paint.color=Color.argb(24,Color.red(cyan),Color.green(cyan),Color.blue(cyan)); paint.strokeWidth=1f
        for(i in 1..8) c.drawLine(w*i/9f,0f,w*i/9f,h,paint)
        for(i in 1..16) c.drawLine(0f,h*i/17f,w,h*i/17f,paint)
    }
    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int,bold:Boolean=true,align:Paint.Align=Paint.Align.CENTER) {
        paint.shader=null; paint.color=color; paint.textSize=size; paint.typeface=if(bold) Typeface.create("sans-serif",Typeface.BOLD) else Typeface.create("sans-serif",Typeface.NORMAL); paint.textAlign=align
        c.drawText(s,x,y,paint)
    }
    private fun glow(c:Canvas,x:Float,y:Float,r:Float,color:Int) {
        paint.color=Color.argb(45,Color.red(color),Color.green(color),Color.blue(color)); c.drawCircle(x,y,r*2.5f,paint)
        paint.color=color; c.drawCircle(x,y,r,paint)
    }
    private fun drawShip(c:Canvas,x:Float,y:Float) {
        glow(c,x,y,8f,cyan)
        val p=Path().apply { moveTo(x,y-27); lineTo(x+19,y+18); lineTo(x,y+10); lineTo(x-19,y+18); close() }
        paint.color=cyan; paint.style=Paint.Style.STROKE; paint.strokeWidth=2.5f; c.drawPath(p,paint); paint.style=Paint.Style.FILL
        paint.color=Color.argb(110,Color.red(cyan),Color.green(cyan),Color.blue(cyan)); c.drawCircle(x,y,5f,paint)
    }
    private fun drawThing(c:Canvas,t:Thing,w:Float,h:Float) {
        val x=t.x*w; val y=t.y*h
        if(t.crystal) {
            paint.color=Color.argb(45,Color.red(cyan),Color.green(cyan),Color.blue(cyan)); c.drawCircle(x,y,t.r*2.4f,paint)
            val p=Path().apply { moveTo(x,y-t.r*1.5f); lineTo(x+t.r,y); lineTo(x,y+t.r*1.5f); lineTo(x-t.r,y); close() }
            paint.color=cyan; c.drawPath(p,paint)
        } else {
            paint.color=Color.argb(55,Color.red(pink),Color.green(pink),Color.blue(pink)); c.drawCircle(x,y,t.r*2.2f,paint)
            paint.color=pink; paint.style=Paint.Style.STROKE; paint.strokeWidth=3f; c.drawRoundRect(x-t.r,y-t.r,x+t.r,y+t.r,7f,7f,paint); paint.style=Paint.Style.FILL
            paint.color=white; c.drawCircle(x,y,3f,paint)
        }
    }
    private fun drawHud(c:Canvas,w:Float) {
        text(c,"SCORE  $score",24f,42f,18f,white,true,Paint.Align.LEFT)
        text(c,"BEST  $best",24f,68f,12f,Color.LTGRAY,false,Paint.Align.LEFT)
        text(c,"◆ $crystals",w-88f,42f,18f,cyan)
        paint.color=Color.argb(100,Color.red(cyan),Color.green(cyan),Color.blue(cyan)); paint.style=Paint.Style.STROKE; paint.strokeWidth=2f
        c.drawCircle(w-34f,40f,17f,paint); paint.style=Paint.Style.FILL
        text(c,if(mode==Mode.PAUSED) "▶" else "Ⅱ",w-34f,46f,17f,white)
    }
    private fun drawMenu(c:Canvas,w:Float,h:Float) {
        text(c,"NEON",w/2,h*.27f,62f,cyan)
        text(c,"DODGE",w/2,h*.27f+61f,62f,pink)
        text(c,"MOVE  •  DODGE  •  SURVIVE",w/2,h*.27f+112f,13f,white,false)
        drawShip(c,w/2,h*.49f)
        text(c,"DRAG TO MOVE",w/2,h*.62f,15f,Color.LTGRAY)
        text(c,"AVOID PINK  •  COLLECT CYAN",w/2,h*.66f,12f,cyan,false)
        button(c,w/2,h*.77f,"START GAME")
        text(c,"BEST SCORE  $best",w/2,h*.87f,14f,white,false)
    }
    private fun button(c:Canvas,x:Float,y:Float,label:String) {
        paint.color=Color.argb(35,Color.red(cyan),Color.green(cyan),Color.blue(cyan)); c.drawRoundRect(x-112,y-28,x+112,y+28,16f,16f,paint)
        paint.color=cyan; paint.style=Paint.Style.STROKE; paint.strokeWidth=2f; c.drawRoundRect(x-112,y-28,x+112,y+28,16f,16f,paint); paint.style=Paint.Style.FILL
        text(c,label,x,y+7,17f,white)
    }
    private fun drawOverlay(c:Canvas,w:Float,h:Float,title:String,sub:String,action:String) {
        paint.color=Color.argb(205,4,7,18); c.drawRect(0f,0f,w,h,paint)
        text(c,title,w/2,h*.39f,38f,if(mode==Mode.OVER) pink else cyan)
        text(c,sub,w/2,h*.46f,15f,white,false)
        button(c,w/2,h*.56f,action)
        if(mode==Mode.OVER) text(c,"BEST  $best",w/2,h*.64f,14f,Color.LTGRAY,false)
    }
    private fun start() { things.clear(); score=0; scoreProgress=0f; crystals=0; spawn=0f; elapsed=0f; playerX=.5f; mode=Mode.PLAYING; last=System.nanoTime(); invalidate() }
    private fun update(dt:Float) {
        elapsed+=dt
        scoreProgress += dt * 12f
        score = scoreProgress.toInt() + crystals * 35
        spawn-=dt
        val difficulty=1f+(elapsed/24f).coerceAtMost(2.4f)
        if(spawn<=0f) {
            val crystal=Random.nextFloat()<.27f
            things.add(Thing(Random.nextFloat()*.84f+.08f,-.05f,if(crystal) 9f else 15f,(.42f+Random.nextFloat()*.25f)*difficulty,crystal))
            spawn=(.68f-elapsed*.004f).coerceAtLeast(.24f)
        }
        val iterator=things.iterator()
        while(iterator.hasNext()) {
            val t=iterator.next(); t.y+=t.speed*dt
            if(t.y>.88f && abs(t.x-playerX)<(if(t.crystal) .045f else .065f)) {
                if(t.crystal) { crystals++; score = scoreProgress.toInt() + crystals * 35; iterator.remove(); continue }
                else { mode=Mode.OVER; if(score>best) { best=score; prefs.edit().putInt("best",best).apply() }; break }
            }
            if(t.y>1.1f) iterator.remove()
        }
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        val x=e.x/width.coerceAtLeast(1); val y=e.y/height.coerceAtLeast(1)
        when(e.action) {
            MotionEvent.ACTION_DOWN -> {
                if(mode==Mode.PLAYING && y<.12f && x>.78f) { mode=Mode.PAUSED; invalidate(); return true }
                if(mode==Mode.MENU) { start(); return true }
                if(mode==Mode.PAUSED) { mode=Mode.PLAYING; last=System.nanoTime(); invalidate(); return true }
                if(mode==Mode.OVER) { start(); return true }
                dragging=true; playerX=x.coerceIn(.06f,.94f); invalidate(); return true
            }
            MotionEvent.ACTION_MOVE -> if(dragging && mode==Mode.PLAYING) { playerX=x.coerceIn(.06f,.94f); invalidate(); return true }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> { dragging=false; return true }
        }
        return true
    }
    override fun onVisibilityChanged(changedView:View,visibility:Int) {
        super.onVisibilityChanged(changedView,visibility)
        if(visibility!=VISIBLE && mode==Mode.PLAYING) mode=Mode.PAUSED
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); last=System.nanoTime(); postInvalidateOnAnimation() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow() }
}
