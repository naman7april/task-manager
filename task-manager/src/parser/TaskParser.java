package parser;

/** Turns free text into a task draft. See README, "Writing your own parser". */
public interface TaskParser {
    ParsedTask parse(String text, String today);
}
