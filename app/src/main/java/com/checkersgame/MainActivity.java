package com.checkersgame;

import android.app.*;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    int[][] b=new int[8][8];
    int turn=1, sr=-1, sc=-1;
    boolean chain=false, computer=false, busy=false;
    Board board; TextView status;
    final int[] dr={-1,-1,1,1}, dc={-1,1,-1,1};
    public void onCreate(Bundle s){super.onCreate(s); menu();}
    void menu(){
        new AlertDialog.Builder(this).setTitle("CheckersGame")
          .setItems(new String[]{"Два игрока","Против компьютера"},(d,i)->{computer=i==1; start();})
          .setCancelable(false).show();
    }
    void start(){
        b=new int[8][8]; turn=1; sr=sc=-1; chain=busy=false;
        for(int r=0;r<8;r++) for(int c=0;c<8;c++)
            if((r+c)%2==1) b[r][c]=r<3?-1:r>4?1:0;
        LinearLayout l=new LinearLayout(this); l.setOrientation(1);
        l.setBackgroundColor(0xff242424);
        status=new TextView(this); status.setTextColor(-1); status.setTextSize(20);
        status.setGravity(17); l.addView(status);
        board=new Board(); l.addView(board,new LinearLayout.LayoutParams(-1,0,1));
        Button reset=new Button(this); reset.setText("Новая игра"); reset.setOnClickListener(v->{busy=false; menu();}); l.addView(reset);
        setContentView(l); update();
    }
    static class Move {
        int r,c,x,y,cr,cc;
        Move(int r,int c,int x,int y,int cr,int cc){this.r=r;this.c=c;this.x=x;this.y=y;this.cr=cr;this.cc=cc;}
        boolean capture(){return cr>=0;}
    }
    boolean in(int r,int c){return r>=0&&r<8&&c>=0&&c<8;}
    ArrayList<Move> moves(int r,int c,boolean capture){
        ArrayList<Move> a=new ArrayList<>(); int p=b[r][c]; if(p==0)return a;
        for(int k=0;k<4;k++){
            int u=dr[k],v=dc[k],x=r+u,y=c+v;
            if(Math.abs(p)==2){
                int er=-1,ec=-1;
                while(in(x,y)){
                    if(b[x][y]!=0){
                        if(!capture||er!=-1||b[x][y]*p>0)break;
                        er=x;ec=y;
                    }else if(capture&&er!=-1)a.add(new Move(r,c,x,y,er,ec));
                    else if(!capture)a.add(new Move(r,c,x,y,-1,-1));
                    x+=u;y+=v;
                }
            }else if(capture){
                int xx=x+u,yy=y+v;
                if(in(xx,yy)&&b[x][y]*p<0&&b[xx][yy]==0)a.add(new Move(r,c,xx,yy,x,y));
            }else if(u==-Integer.signum(p)&&in(x,y)&&b[x][y]==0)
                a.add(new Move(r,c,x,y,-1,-1));
        }
        return a;
    }
    ArrayList<Move> legal(){
        ArrayList<Move> a=new ArrayList<>();
        if(chain)return moves(sr,sc,true);
        for(int r=0;r<8;r++)for(int c=0;c<8;c++)if(b[r][c]*turn>0)a.addAll(moves(r,c,true));
        if(!a.isEmpty())return a;
        for(int r=0;r<8;r++)for(int c=0;c<8;c++)if(b[r][c]*turn>0)a.addAll(moves(r,c,false));
        return a;
    }
    void play(Move m){
        int p=b[m.r][m.c]; b[m.r][m.c]=0; b[m.x][m.y]=p;
        if(m.capture())b[m.cr][m.cc]=0;
        if(Math.abs(p)==1&&((p>0&&m.x==0)||(p<0&&m.x==7)))b[m.x][m.y]=p*2;
        sr=m.x;sc=m.y;
        if(m.capture()&&!moves(sr,sc,true).isEmpty()){chain=true;update();return;}
        chain=false;sr=sc=-1;turn=-turn;update();
        if(computer&&turn==-1&&!legal().isEmpty()){
            busy=true; Board current=board;
            current.postDelayed(()->{if(board!=current||!busy)return; busy=false; bot();},350);
        }
    }
    void bot(){
        ArrayList<Move>a=legal();if(a.isEmpty())return;
        Move best=a.get(new Random().nextInt(a.size()));
        for(Move m:a)if(m.capture()&&(!best.capture()||Math.abs(b[m.cr][m.cc])>Math.abs(b[best.cr][best.cc])))best=m;
        play(best);
        if(chain){busy=true;Board current=board;current.postDelayed(()->{if(board==current&&busy){busy=false;bot();}},300);}
    }
    void update(){
        if(board==null)return;
        if(legal().isEmpty())status.setText("Победили "+(turn==1?"чёрные":"белые"));
        else status.setText("Ход: "+(turn==1?"белые":"чёрные")+(chain?" — продолжите взятие":""));
        board.invalidate();
    }
    class Board extends View{
        Paint p=new Paint(1);
        Board(){super(MainActivity.this);}
        protected void onDraw(Canvas canvas){
            float s=Math.min(getWidth(),getHeight())/8f;
            float ox=(getWidth()-8*s)/2,oy=(getHeight()-8*s)/2;
            ArrayList<Move> a=legal();
            for(int r=0;r<8;r++)for(int c=0;c<8;c++){
                float x=ox+c*s,y=oy+r*s;
                p.setColor((r+c)%2==0?0xffead9b7:0xff916a47);
                canvas.drawRect(x,y,x+s,y+s,p);
                if(r==sr&&c==sc){p.setColor(0xffe6b849);canvas.drawRect(x,y,x+s,y+s,p);}
                int v=b[r][c];
                if(v!=0){
                    p.setColor(0xff30291f);canvas.drawCircle(x+s/2,y+s/2,s*.40f,p);
                    p.setColor(v>0?0xfffaf3df:0xff292929);canvas.drawCircle(x+s/2,y+s/2,s*.36f,p);
                    p.setColor(v>0?0xffb5a689:0xff777777);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(s*.025f);
                    canvas.drawCircle(x+s/2,y+s/2,s*.26f,p);p.setStyle(Paint.Style.FILL);
                    if(Math.abs(v)==2){p.setColor(0xffd7a928);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(s*.38f);canvas.drawText("★",x+s/2,y+s*.64f,p);}
                }
            }
            for(Move m:a)if(m.r==sr&&m.c==sc){p.setColor(0xff81c76a);canvas.drawCircle(ox+(m.y+.5f)*s,oy+(m.x+.5f)*s,s*.10f,p);}
        }
        public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()!=MotionEvent.ACTION_UP)return true;
            if(busy||(computer&&turn==-1))return true;
            float s=Math.min(getWidth(),getHeight())/8f;
            float x=e.getX()-(getWidth()-8*s)/2,y=e.getY()-(getHeight()-8*s)/2;
            if(x<0||y<0)return true;int c=(int)(x/s),r=(int)(y/s);if(!in(r,c))return true;
            ArrayList<Move>a=legal();
            for(Move m:a)if(m.r==sr&&m.c==sc&&m.x==r&&m.y==c){play(m);return true;}
            if(!chain&&b[r][c]*turn>0){sr=r;sc=c;invalidate();}
            return true;
        }
    }
}
