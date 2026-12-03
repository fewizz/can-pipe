package fewizz.canpipe.util;

import java.util.function.Supplier;

public class WrappedStringSupplierWithExtraElement<T> implements Supplier<String> {

    private final Supplier<String> original;
    private final T element;

    public WrappedStringSupplierWithExtraElement(Supplier<String> original, T element) {
        this.original = original;
        this.element = element;
    }

    @Override
    public String get() {
        return this.original.get();
    }

    public T element() {
        return this.element;
    }

}
