package com.example.toolbox.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

@Configuration
public class SqliteConfig {

    @Bean
    public DataSource dataSource(@Value("${sqlite.path}") String path) throws IOException {
        Path dbPath = Paths.get(path).toAbsolutePath();
        Path parent = dbPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbPath);
        return dataSource;
    }

    @Bean
    public ApplicationRunner sqliteInitializer(DataSource dataSource,
                                               @Value("classpath:schema.sql") Resource schema) {
        return args -> {
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA busy_timeout=5000");
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA foreign_keys=ON");

                String ddl = new String(schema.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                for (String sql : ddl.split(";")) {
                    if (!sql.isBlank()) {
                        statement.execute(sql);
                    }
                }
                seedTools(connection);
            }
        };
    }

    private void seedTools(Connection connection) throws SQLException {
        // 每次启动都执行，INSERT OR IGNORE 保证幂等：已有工具不受影响，新增工具自动补齐
        String[][] categories = {
                {"text", "文本处理", "统计、去重、格式转换", "1"},
                {"encode", "编码转换", "文本编码与摘要计算", "2"},
                {"image", "图片工具", "浏览器本地图片处理", "3"},
                {"dev", "开发工具", "程序员日常调试工具", "4"},
                {"convert", "格式换算", "单位与进制互转", "5"},
                {"life", "生活计算", "健康与日期计算", "6"}
        };
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR IGNORE INTO category(code, name, description, sort_order) VALUES (?,?,?,?)")) {
            for (String[] row : categories) {
                for (int i = 0; i < row.length; i++) {
                    ps.setString(i + 1, row[i]);
                }
                ps.addBatch();
            }
            ps.executeBatch();
        }

        String[][] tools = {
                {"word-count", "字数统计", "text", "统计字符、中文、单词、行数与段落", "文", "/tool/word-count", "统计,字数,行数", "1"},
                {"text-dedupe", "文本去重", "text", "按行去重并保留原有顺序", "文", "/tool/text-dedupe", "去重,按行", "2"},
                {"case-convert", "大小写转换", "text", "大小写、驼峰与下划线互转", "文", "/tool/case-convert", "大小写,驼峰", "3"},
                {"base64", "Base64 编解码", "encode", "文本与 Base64 双向互转", "码", "/tool/base64", "Base64,编码", "1"},
                {"url-encode", "URL 编解码", "encode", "URL 编码与解码", "码", "/tool/url-encode", "URL,编码", "2"},
                {"sha256", "SHA-256 计算", "encode", "浏览器本地计算文本摘要", "码", "/tool/sha256", "哈希,摘要", "3"},
                {"image-compress", "图片压缩", "image", "调整尺寸与质量压缩图片", "图", "/tool/image-compress", "压缩,图片", "1"},
                {"image-format", "图片格式转换", "image", "PNG、JPEG、WebP 互转", "图", "/tool/image-format", "格式,图片", "2"},
                {"json-format", "JSON 格式化", "dev", "格式化、压缩与语法校验", "开", "/tool/json-format", "JSON,格式化", "1"},
                {"timestamp", "时间戳转换", "dev", "秒/毫秒时间戳与日期互转", "开", "/tool/timestamp", "时间戳,日期", "2"},
                {"regex-test", "正则测试", "dev", "实时匹配与捕获组查看", "开", "/tool/regex-test", "正则,匹配", "3"},
                {"unit-convert", "单位换算", "convert", "长度、重量、温度、面积换算", "换", "/tool/unit-convert", "单位,换算", "1"},
                {"radix-convert", "进制转换", "convert", "二进制、八进制、十六进制互转", "换", "/tool/radix-convert", "进制,转换", "2"},
                {"bmi", "BMI 计算", "life", "体重指数与体型区间判断", "生", "/tool/bmi", "BMI,健康", "1"},
                {"date-calc", "日期计算", "life", "日期间隔与日期加减", "生", "/tool/date-calc", "日期,间隔", "2"},

                {"text-reverse", "文本反转", "text", "按字符、单词或行反转文本", "文", "/tool/text-reverse", "反转,文本", "4"},
                {"line-filter", "按行筛选", "text", "按关键词或正则保留、排除行", "文", "/tool/line-filter", "筛选,行,正则", "5"},
                {"text-diff", "文本对比", "text", "按行或按词对比两段文本差异", "文", "/tool/text-diff", "对比,差异,diff", "6"},
                {"html-entity", "HTML 实体", "encode", "HTML 特殊字符转义与还原", "码", "/tool/html-entity", "HTML,实体,转义", "4"},
                {"hash", "哈希计算", "encode", "SHA-1/256/384/512 摘要计算", "码", "/tool/hash", "哈希,SHA,摘要", "5"},
                {"image-base64", "图片转 Base64", "image", "图片读取为 Data URL 并导出", "图", "/tool/image-base64", "Base64,图片", "3"},
                {"uuid", "UUID 生成", "dev", "批量生成标准 UUID v4", "开", "/tool/uuid", "UUID,随机", "4"},
                {"password-gen", "随机密码", "dev", "自定义字符集的强随机密码", "开", "/tool/password-gen", "密码,随机", "5"},
                {"json-to-csv", "JSON 转 CSV", "dev", "对象数组转换为 CSV 表格", "开", "/tool/json-to-csv", "JSON,CSV,转换", "6"},
                {"color-convert", "颜色转换", "dev", "HEX、RGB、HSL 互转与预览", "开", "/tool/color-convert", "颜色,HEX,RGB", "7"},
                {"pipeline", "工具流水线", "dev", "把多个工具串成一条链，保存常用配方", "开", "/tool/pipeline", "流水线,组合,批量,配方", "8"},
                {"aes", "AES 加解密", "encode", "AES-GCM 对称加解密，口令派生密钥", "密", "/tool/aes", "AES,加密,解密", "9"},
                {"jwt-decode", "JWT 解码", "encode", "展开 Header 与 Payload，不校验签名", "密", "/tool/jwt-decode", "JWT,Token,解码", "10"},
                {"morse-code", "摩斯电码", "encode", "英文与摩斯码互转", "密", "/tool/morse-code", "摩斯,电码", "11"},
                {"http-status", "HTTP 状态码", "dev", "常用状态码速查与搜索", "查", "/tool/http-status", "HTTP,状态码", "9"},
                {"cron-explain", "Cron 表达式", "dev", "五段 Cron 表达式逐段解释", "查", "/tool/cron-explain", "Cron,定时任务", "10"},
                {"ua-parse", "UA 解析", "dev", "解析浏览器、系统、设备和内核", "查", "/tool/ua-parse", "UA,User-Agent", "11"},
                {"mortgage-calc", "房贷计算", "life", "等额本息与等额本金月供计算", "算", "/tool/mortgage-calc", "房贷,月供,贷款", "3"},
                {"tax-calc", "个税计算", "life", "月度工资个税与税后收入估算", "算", "/tool/tax-calc", "个税,工资,税率", "4"},
                {"random-pick", "随机抽签", "life", "名单随机抽取与打乱顺序", "抽", "/tool/random-pick", "抽签,随机,名单", "5"},
                {"pomodoro", "番茄钟", "life", "专注与休息自动切换计时", "钟", "/tool/pomodoro", "番茄钟,计时,专注", "6"}
        };
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR IGNORE INTO tool(code,name,category,description,icon,route,tags,sort_order) VALUES (?,?,?,?,?,?,?,?)")) {
            for (String[] row : tools) {
                for (int i = 0; i < row.length; i++) {
                    ps.setString(i + 1, row[i]);
                }
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
