package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.BasicFileAttributes;


public class SimpleFileVisitor<T> implements FileVisitor<T> {
    protected SimpleFileVisitor() { }
    @Override public FileVisitResult preVisitDirectory(T dir, BasicFileAttributes a) throws IOException { if (dir == null || a == null) throw new NullPointerException(); return FileVisitResult.CONTINUE; }
    @Override public FileVisitResult visitFile(T file, BasicFileAttributes a) throws IOException { if (file == null || a == null) throw new NullPointerException(); return FileVisitResult.CONTINUE; }
    @Override public FileVisitResult visitFileFailed(T file, IOException e) throws IOException { if (file == null) throw new NullPointerException(); throw e; }
    @Override public FileVisitResult postVisitDirectory(T dir, IOException e) throws IOException { if (dir == null) throw new NullPointerException(); if (e != null) throw e; return FileVisitResult.CONTINUE; }
}
