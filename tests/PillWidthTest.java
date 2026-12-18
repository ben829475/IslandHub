package dev.ben.island;

public final class PillWidthTest {
    private static int count;
    private static void expect(boolean condition) {
        if(!condition)throw new AssertionError("Width check "+count);
        count++;
    }
    public static void main(String[] args) {
        for(int screen:new int[]{320,411,720,1080,1440}) {
            for(int base:new int[]{157,158,250}) {
                for(int offset:new int[]{0,-30,30}) {
                    int left=(screen-base)/2+offset;
                    PillWidth p=new PillWidth(screen,base,left,false,301,8);
                    int origin=left+(base-23)/2;
                    expect(p.frame(base)==base);
                    expect(p.fit(25,25,48,48,0,8)==base);
                    expect(p.maximum<=301 && p.maximum>=base);
                    int last=base;
                    for(int w=base;w<325;w+=3) {
                        int width=p.frame(w);
                        int x=p.x(width);
                        expect(width>=last && width<=p.maximum);
                        expect(x>=0 && x+width<=screen);
                        expect(2*x+width==2*left+base);
                        MergedLayout m=MergedLayout.calculate(width,30,23,1,4,4,0);
                        expect(x+m.ringX==origin);
                        expect(m.leftEnd+4<=m.ringX && m.ringX+23+4<=m.rightStart);
                        last=width;
                    }
                }
            }
        }
        PillWidth p=new PillWidth(412,158,127,false,300,8);
        expect(p.fit(30,20,54,54,32,8)==190);
        expect(p.fit(70,90,54,54,32,8)==230);
        expect(p.fit(200,55,54,54,32,8)==300);
        expect(p.fit(55,200,54,54,32,8)==300);
        expect(p.respectIndicator(311,22,4)==202);
        expect(p.respectIndicator(79,22,4)==202);
        expect(new PillWidth(412,158,127,false,150,8).maximum==158);
        PillWidth compact=new PillWidth(412,94,191,true,300,8);
        expect(compact.x(180)==191 && compact.maximum==213);
        expect(compact.fit(100,60,55,55,16,8)==142);
        expect(PillWidth.reserveLeft(412,158,0,124,0)==158);
        expect(PillWidth.reserveLeft(412,158,0,124,135)==142);
        expect(PillWidth.reserveLeft(412,158,0,124,176)==124);
        expect(PillWidth.reserveLeft(412,158,-6,124,135)==130);
        for(int screen:new int[]{411,412,1080,1440}) {
            for(int space=0;space<=(screen-124)/2;space++) {
                int width=PillWidth.reserveLeft(screen,210,0,124,space);
                PillWidth safe=new PillWidth(screen,width,(screen-width)/2,false,screen,8,space);
                expect(width>=124 && width<=210);
                expect(safe.x(safe.maximum)>=space);
                expect(safe.x(safe.maximum)+(safe.maximum-24)/2==(screen-210)/2+(210-24)/2);
            }
        }
        System.out.println("Anchored resize: "+count+" checks passed");
    }
}
