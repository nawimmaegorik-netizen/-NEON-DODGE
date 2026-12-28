package com.neondodge.game

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

class NeonGameView(context: Context) : View(context) {
    private enum class State { MENU, PLAYING, OVER, LEVEL }
    private data class StuckKnife(var angle: Float)
    private data class Apple(var angle: Float, var collected: Boolean = false)
    private data class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int)

    private val prefs = context.getSharedPreferences("knife_hit", Context.MODE_PRIVATE)
    private var best = prefs.getInt("best", 0)
    private var state = State.MENU
    private var score = 0
    private var level = 1
    private var knivesLeft = 7
    private var applesTotal = 0
    private var rotation = 0f
    private var rotationSpeed = 1.25f
    private var direction = 1f
    private var throwProgress = 0f
    private var throwing = false
    private var shake = 0f
    private var elapsed = 0f
    private var lastTime = 0L
    private var levelBanner = 0f
    private val stuck = mutableListOf<StuckKnife>()
    private val apples = mutableListOf<Apple>()
    private val particles = mutableListOf<Particle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wood = Paint(Paint.ANTI_ALIAS_FLAG)
    private val white = Color.rgb(245, 246, 250)
    private val gold = Color.rgb(255, 190, 65)
    private val cyan = Color.rgb(78, 224, 255)
    private val red = Color.rgb(238, 65, 75)
    private val bg = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 1800f,
            intArrayOf(Color.rgb(17, 20, 29), Color.rgb(30, 25, 30), Color.rgb(12, 15, 23)),
            null, Shader.TileMode.CLAMP)
    }
    private val stars = List(48) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()*1.7f+.4f) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastTime == 0L) 0f else ((now-lastTime)/1_000_000_000f).coerceIn(0f,.05f)
        lastTime = now
        if (state == State.PLAYING || state == State.LEVEL) update(dt)
        val w=width.toFloat(); val h=height.toFloat()
        canvas.drawRect(0f,0f,w,h,bg)
        stars.forEach { s ->
            paint.color=Color.argb(110,180,195,220)
            canvas.drawCircle(s[0]*w,s[1]*h,s[2],paint)
        }
        val cx=w/2f; val cy=h*.39f
        val radius=min(w*.235f,h*.14f).coerceAtLeast(72f)
        if (shake>0f) canvas.translate(Random.nextFloat()*shake-shake/2,Random.nextFloat()*shake-shake/2)
        when(state) {
            State.MENU -> drawMenu(canvas,w,h)
            else -> {
                drawHud(canvas,w)
                drawLog(canvas,cx,cy,radius)
                drawApples(canvas,cx,cy,radius)
                drawStuckKnives(canvas,cx,cy,radius)
                if(throwing) drawFlyingKnife(canvas,cx,cy,radius)
                drawParticles(canvas,dt)
                drawWaitingKnife(canvas,cx,cy,radius)
                if(state==State.LEVEL) drawLevelBanner(canvas,w,h)
                if(state==State.OVER) drawGameOver(canvas,w,h)
            }
        }
        if(state==State.PLAYING || state==State.LEVEL) postInvalidateOnAnimation()
    }

    private fun update(dt:Float) {
        elapsed+=dt
        rotation += direction*rotationSpeed*dt
        if(rotation>PI.toFloat()*2) rotation-=PI.toFloat()*2
        if(rotation<0f) rotation+=PI.toFloat()*2
        if(throwing) {
            throwProgress += dt*4.8f
            if(throwProgress>=1f) resolveThrow()
        }
        if(state==State.LEVEL) {
            levelBanner-=dt
            if(levelBanner<=0f) state=State.PLAYING
        }
        shake=(shake-dt*28f).coerceAtLeast(0f)
        val it=particles.iterator()
        while(it.hasNext()) {
            val p=it.next(); p.x+=p.vx*dt; p.y+=p.vy*dt; p.vy+=180f*dt; p.life-=dt
            if(p.life<=0f) it.remove()
        }
    }

    private fun resolveThrow() {
        throwing=false; throwProgress=0f
        val impact=(PI.toFloat()*1.5f-rotation+PI.toFloat()*2)%(PI.toFloat()*2)
        val collision=stuck.any { angularDistance(it.angle,impact)<.19f }
        if(collision) {
            shake=15f
            burst(width/2f,height*.39f,red,22)
            state=State.OVER
            if(score>best) { best=score; prefs.edit().putInt("best",best).apply() }
            return
        }
        stuck.add(StuckKnife(impact))
        knivesLeft--
        val apple=apples.firstOrNull { !it.collected && angularDistance(it.angle,impact)<.27f }
        if(apple!=null) {
            apple.collected=true; applesTotal++; score+=5
            burst(width/2f,height*.39f,red,14)
        }
        score+=1
        if(knivesLeft<=0) {
            level++
            knivesLeft=7+((level-1)/3).coerceAtMost(5)
            rotationSpeed=(1.25f+level*.12f).coerceAtMost(3.2f)
            direction=if(level%2==0) -1f else 1f
            stuck.clear()
            apples.clear()
            val count=(level%3)+1
            repeat(count) { i -> apples.add(Apple((i*2.15f+Random.nextFloat()*.5f)%(PI.toFloat()*2))) }
            state=State.LEVEL; levelBanner=1.35f
        }
    }

    private fun angularDistance(a:Float,b:Float):Float {
        val d=abs((a-b)%(PI.toFloat()*2))
        return min(d,PI.toFloat()*2-d)
    }

    private fun drawLog(c:Canvas,cx:Float,cy:Float,r:Float) {
        paint.color=Color.argb(70,0,0,0); c.drawCircle(cx+5,cy+8,r+8,paint)
        paint.shader=RadialGradient(cx-r*.25f,cy-r*.35f,r*1.5f,
            intArrayOf(Color.rgb(201,139,73),Color.rgb(145,82,42),Color.rgb(91,48,31)),null,Shader.TileMode.CLAMP)
        c.drawCircle(cx,cy,r,paint); paint.shader=null
        paint.color=Color.rgb(76,42,29); paint.style=Paint.Style.STROKE; paint.strokeWidth=5f
        c.drawCircle(cx,cy,r-2,paint); paint.style=Paint.Style.FILL
        paint.color=Color.argb(80,65,35,20); paint.strokeWidth=2f
        for(i in 0..5) {
            val a=i*PI.toFloat()/3f+.3f
            c.drawLine(cx+cos(a)*r*.2f,cy+sin(a)*r*.2f,cx+cos(a)*r*.82f,cy+sin(a)*r*.82f,paint)
        }
        paint.color=Color.rgb(83,45,29); c.drawCircle(cx,cy,r*.13f,paint)
        paint.color=Color.rgb(183,125,67); c.drawCircle(cx,cy,r*.075f,paint)
        paint.color=Color.argb(120,255,220,150); paint.style=Paint.Style.STROKE; paint.strokeWidth=2f
        c.drawCircle(cx,cy,r*.92f,paint); paint.style=Paint.Style.FILL
    }

    private fun drawKnife(c:Canvas,x:Float,y:Float,angle:Float,scale:Float=1f) {
        c.save(); c.translate(x,y); c.rotate(angle*180f/PI.toFloat())
        val blade=Path().apply { moveTo(-5*scale,0f); lineTo(0f,-43*scale); lineTo(5*scale,0f); close() }
        paint.color=Color.rgb(224,231,236); c.drawPath(blade,paint)
        paint.color=Color.WHITE; paint.strokeWidth=1.5f*scale; c.drawLine(0f,-39*scale,0f,-5*scale,paint)
        paint.color=Color.rgb(112,66,42); c.drawRoundRect(-5*scale,0f,5*scale,24*scale,3f*scale,3f*scale,paint)
        paint.color=gold; c.drawRect(-5*scale,2*scale,5*scale,6*scale,paint)
        c.restore()
    }

    private fun drawStuckKnives(c:Canvas,cx:Float,cy:Float,r:Float) {
        stuck.forEach { k ->
            val a=k.angle+rotation
            val x=cx+cos(a)*(r-3f); val y=cy+sin(a)*(r-3f)
            drawKnife(c,x,y,a+PI.toFloat()/2f,.88f)
        }
    }

    private fun drawApples(c:Canvas,cx:Float,cy:Float,r:Float) {
        apples.filter { !it.collected }.forEach { apple ->
            val a=apple.angle+rotation
            val x=cx+cos(a)*(r+23f); val y=cy+sin(a)*(r+23f)
            paint.color=red; c.drawCircle(x,y,10f,paint)
            paint.color=Color.rgb(255,135,125); c.drawCircle(x-3,y-3,3f,paint)
            paint.color=Color.rgb(76,160,75); c.drawOval(x-1,y-16,x+9,y-10,paint)
            paint.color=Color.rgb(98,66,39); paint.strokeWidth=2f; c.drawLine(x,y-9,x+1,y-15,paint)
        }
    }

    private fun drawWaitingKnife(c:Canvas,cx:Float,cy:Float,r:Float) {
        if(!throwing) drawKnife(c,cx,cy+r+94f,0f,1f)
        text(c,"TAP TO THROW",cx,cy+r+153f,13f,Color.LTGRAY)
    }

    private fun drawFlyingKnife(c:Canvas,cx:Float,cy:Float,r:Float) {
        val y=cy+r+94f-(r+94f)*throwProgress
        drawKnife(c,cx,y,0f,1f)
    }

    private fun burst(x:Float,y:Float,color:Int,count:Int) {
        repeat(count) {
            val a=Random.nextFloat()*PI.toFloat()*2
            val speed=70f+Random.nextFloat()*190f
            particles.add(Particle(x,y,cos(a)*speed,sin(a)*speed,.35f+Random.nextFloat()*.45f,color))
        }
    }

    private fun drawParticles(c:Canvas,dt:Float) {
        particles.forEach { p ->
            paint.color=Color.argb((255*(p.life/.8f).coerceIn(0f,1f)).toInt(),Color.red(p.color),Color.green(p.color),Color.blue(p.color))
            c.drawCircle(p.x,p.y,2.5f,paint)
        }
    }

    private fun drawHud(c:Canvas,w:Float) {
        text(c,"SCORE",24f,42f,11f,Color.LTGRAY,Paint.Align.LEFT)
        text(c,"$score",24f,72f,25f,white,Paint.Align.LEFT)
        text(c,"BEST  $best",w-22f,39f,12f,gold,Paint.Align.RIGHT)
        text(c,"LEVEL  $level",w/2f,43f,14f,white)
        val start=w/2f-(knivesLeft-1)*11f
        for(i in 0 until knivesLeft) drawKnife(c,start+i*22f,91f,0f,.32f)
    }

    private fun drawMenu(c:Canvas,w:Float,h:Float) {
        text(c,"KNIFE",w/2,h*.25f,53f,gold)
        text(c,"HIT",w/2,h*.25f+55f,53f,white)
        val cx=w/2; val cy=h*.49f; val r=min(w*.22f,h*.12f)
        drawLog(c,cx,cy,r)
        drawKnife(c,cx,cy+r-3,PI.toFloat()/2f,.75f)
        text(c,"THROW • HIT • SURVIVE",w/2,h*.68f,14f,Color.LTGRAY)
        text(c,"Don't hit another knife.",w/2,h*.715f,12f,Color.LTGRAY,Paint.Align.CENTER,false)
        button(c,w/2,h*.81f,"PLAY")
        text(c,"BEST  $best",w/2,h*.90f,13f,gold)
    }

    private fun drawLevelBanner(c:Canvas,w:Float,h:Float) {
        paint.color=Color.argb(180,0,0,0); c.drawRect(0f,h*.30f,w,h*.48f,paint)
        text(c,"LEVEL $level",w/2,h*.405f,32f,gold)
    }

    private fun drawGameOver(c:Canvas,w:Float,h:Float) {
        paint.color=Color.argb(215,7,9,15); c.drawRect(0f,0f,w,h,paint)
        text(c,"GAME OVER",w/2,h*.39f,34f,red)
        text(c,"SCORE  $score",w/2,h*.46f,18f,white)
        text(c,"BEST  $best     APPLES  $applesTotal",w/2,h*.50f,13f,gold)
        button(c,w/2,h*.59f,"TRY AGAIN")
        text(c,"TAP TO RESTART",w/2,h*.68f,11f,Color.LTGRAY)
    }

    private fun button(c:Canvas,x:Float,y:Float,label:String) {
        paint.color=Color.argb(45,255,190,65); c.drawRoundRect(x-100,y-27,x+100,y+27,15f,15f,paint)
        paint.color=gold; paint.style=Paint.Style.STROKE; paint.strokeWidth=2f
        c.drawRoundRect(x-100,y-27,x+100,y+27,15f,15f,paint); paint.style=Paint.Style.FILL
        text(c,label,x,y+6f,17f,white)
    }

    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int,align:Paint.Align=Paint.Align.CENTER,bold:Boolean=true) {
        paint.shader=null; paint.color=color; paint.textSize=size; paint.textAlign=align
        paint.typeface=Typeface.create("sans-serif",if(bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(s,x,y,paint)
    }

    private fun startGame() {
        score=0; level=1; knivesLeft=7; applesTotal=0; rotation=0f; rotationSpeed=1.25f; direction=1f
        stuck.clear(); apples.clear(); particles.clear()
        apples.add(Apple(.65f)); apples.add(Apple(2.7f))
        throwing=false; state=State.PLAYING; lastTime=System.nanoTime(); invalidate()
    }

    override fun onTouchEvent(event:MotionEvent):Boolean {
        if(event.action==MotionEvent.ACTION_DOWN) {
            when(state) {
                State.MENU -> startGame()
                State.PLAYING -> if(!throwing) { throwing=true; throwProgress=0f; performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY) }
                State.LEVEL -> Unit
                State.OVER -> startGame()
            }
            invalidate(); return true
        }
        return true
    }

    override fun onVisibilityChanged(changedView:View,visibility:Int) {
        super.onVisibilityChanged(changedView,visibility)
        if(visibility!=VISIBLE && state==State.PLAYING) state=State.MENU
    }
}
