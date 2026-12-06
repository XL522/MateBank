package com.matebank.web;

import java.io.IOException;
import java.util.regex.Pattern;

import com.matebank.service.PhotoService;
import com.matebank.service.PhotoService.PhotoException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@WebServlet(urlPatterns = {"/api/photos", "/api/photos/*"})
public final class PhotoApiServlet extends HttpServlet {
    private static final String DOWNLOAD_SUFFIX = "/download";
    private static final Pattern PAGE_NUMBER = Pattern.compile("[0-9]+");
    private static final Pattern EDGE_WHITESPACE = Pattern.compile("^\\s+|\\s+$", Pattern.UNICODE_CHARACTER_CLASS);

    private final PhotoService photos;

    public PhotoApiServlet() {
        this(new PhotoService());
    }

    PhotoApiServlet(PhotoService photos) {
        this.photos = photos;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getPathInfo() != null) {
            ApiJson.error(response, 404, "NOT_FOUND", "找不到此接口");
            return;
        }
        request.setCharacterEncoding("UTF-8");
        String q = request.getParameter("q");
        String query = q == null ? "" : EDGE_WHITESPACE.matcher(q).replaceAll("");
        if (query.isEmpty()) {
            ApiJson.error(response, 400, "INVALID_INPUT", "请输入关键词");
            return;
        }

        int page;
        try {
            String parameter = request.getParameter("page");
            if (parameter != null && !PAGE_NUMBER.matcher(parameter).matches()) {
                throw new NumberFormatException();
            }
            page = parameter == null ? 1 : Integer.parseInt(parameter);
            if (page < 1) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            ApiJson.error(response, 400, "INVALID_INPUT", "页码必须为正整数");
            return;
        }

        PhotoService.PhotoPage result;
        try {
            result = photos.search(query, page);
        } catch (PhotoException exception) {
            ApiJson.error(response, exception.status(), exception.code(), exception.getMessage());
            return;
        } catch (RuntimeException exception) {
            log("Photo search failed internally: " + exception.getClass().getSimpleName());
            ApiJson.error(response, 500, "INTERNAL_ERROR", "图片模块处理失败，请重试");
            return;
        }
        ApiJson.success(response, result);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getPathInfo();
        if (path == null || !path.endsWith(DOWNLOAD_SUFFIX)) {
            ApiJson.error(response, 404, "NOT_FOUND", "找不到此接口");
            return;
        }
        if (path.length() <= DOWNLOAD_SUFFIX.length() || request.getQueryString() != null
                || request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null) {
            ApiJson.error(response, 400, "INVALID_INPUT", "下载请求只接受路径中的图片 ID");
            return;
        }
        String id = path.substring(1, path.length() - DOWNLOAD_SUFFIX.length());
        PhotoService.PhotoFile file;
        try {
            file = photos.download(id);
        } catch (PhotoException exception) {
            ApiJson.error(response, exception.status(), exception.code(), exception.getMessage());
            return;
        } catch (RuntimeException exception) {
            log("Photo download failed internally: " + exception.getClass().getSimpleName());
            ApiJson.error(response, 500, "INTERNAL_ERROR", "图片模块处理失败，请重试");
            return;
        }

        response.setContentType(file.mime());
        response.setHeader("Content-Disposition", "attachment; filename=\"" + file.filename() + "\"");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "no-store");
        response.setContentLength(file.bytes().length);
        try {
            response.getOutputStream().write(file.bytes());
        } catch (IOException exception) {
            if (response.isCommitted()) {
                throw exception;
            }
            response.reset();
            ApiJson.error(response, 500, "INTERNAL_ERROR", "图片下载失败，请重试");
        }
    }
}
