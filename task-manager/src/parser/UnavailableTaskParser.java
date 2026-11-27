package parser;

import exception.ServiceUnavailableException;

/** Used when there is no API key: answers every call with a 503. */
public class UnavailableTaskParser implements TaskParser {
    @Override
    public ParsedTask parse(String text, String today) {
        throw new ServiceUnavailableException("LLM_API_KEY is not set");
    }
}
