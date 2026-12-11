# identity 映射

26.x 起官方 jar 不再混淆，Mojang 也不再发布 mappings；Fabric 侧没有 yarn，intermediary 的版本号是
0.0.0 的空映射。Loom 仍然要求一份 mappings，且只认 jar 形式，所以这里放一份只有一个 tiny 头的
空映射，效果是「类名原样保留，不做任何重写」。

identity.tiny 是源文件，identity.jar 是它按 Loom 要的结构（jar 内路径 mappings/mappings.tiny）打的包。
改了 tiny 之后按下面的方式重新生成：

    python3 -c "import zipfile;z=zipfile.ZipFile('identity.jar','w',zipfile.ZIP_DEFLATED);z.write('identity.tiny','mappings/mappings.tiny');z.close()"
