package dev.acedia.mcsrpractice.prenav;

/** Display positions count repetitions and modes separately, matching expected_cases. */
final class CalibrationProgress {
    static String active(int completed,int total){return number(completed,total,true)+"/"+Math.max(0,total);}
    static String completed(int completed,int total){return number(completed,total,false)+"/"+Math.max(0,total);}
    static int number(int completed,int total,boolean active){
        if(total<=0)return 0;
        return (int)Math.min(total,Math.max(0L,completed)+(active?1L:0L));
    }
    private CalibrationProgress(){}
}
