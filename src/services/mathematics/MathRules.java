package services.mathematics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Paper practice values and queue policy; no renderer, solver or platform state. */
public final class MathRules {
    public static final int MAX_TASKS=100,MAX_STATEMENT=12000,MAX_TITLE=160;
    public static final class Problem {
        public final String title,statement;
        public Problem(String title,String statement) {
            this.title=title==null?"":title.trim();
            this.statement=statement==null?"":statement.trim();
            if(this.title.length()>MAX_TITLE) throw new IllegalArgumentException("Task title exceeds "+MAX_TITLE+" characters");
            if(this.statement.isEmpty() || this.statement.length()>MAX_STATEMENT) throw new IllegalArgumentException("Task statement must contain 1.."+MAX_STATEMENT+" characters");
        }
    }
    public static final class Sheet {
        public final List<Problem> tasks;
        public final int position;
        public Sheet(List<Problem> tasks,int position) {
            if(tasks==null || tasks.isEmpty() || tasks.size()>MAX_TASKS) throw new IllegalArgumentException("Expected 1.."+MAX_TASKS+" tasks");
            for(Problem task:tasks) if(task==null) throw new IllegalArgumentException("Missing task");
            if(position<0 || position>=tasks.size()) throw new IllegalArgumentException("Task position out of range");
            this.tasks=Collections.unmodifiableList(new ArrayList<>(tasks)); this.position=position;
        }
        public Problem current() { return tasks.get(position); }
        public boolean hasNext() { return position+1<tasks.size(); }
        public boolean hasPrevious() { return position>0; }
        public Sheet next() { return hasNext()?new Sheet(tasks,position+1):this; }
        public Sheet previous() { return hasPrevious()?new Sheet(tasks,position-1):this; }
    }
    private MathRules() { }
}
