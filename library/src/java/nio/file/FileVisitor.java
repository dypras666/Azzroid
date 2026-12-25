package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.BasicFileAttributes;


public interface FileVisitor<T> {
    FileVisitResult preVisitDirectory(T dir, BasicFileAttributes a) throws IOException;
    FileVisitResult visitFile(T file, BasicFileAttributes a) throws IOException;
    FileVisitResult visitFileFailed(T file, IOException e) throws IOException;
    FileVisitResult postVisitDirectory(T dir, IOException e) throws IOException;
}
