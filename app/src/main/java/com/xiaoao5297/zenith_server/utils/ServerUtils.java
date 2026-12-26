package com.xiaoao5297.zenith_server.utils;

import android.annotation.*;
import android.content.*;
import android.content.res.*;
import android.os.*;
import android.util.Log;

import java.io.*;
import java.lang.Process;
import java.net.*;
import java.nio.charset.*;
import java.security.cert.*;
import java.util.*;

import javax.net.ssl.*;

import com.xiaoao5297.zenith_server.activity.*;
import com.xiaoao5297.zenith_server.exception.*;
import com.xiaoao5297.zenith_server.fragment.*;

@SuppressWarnings({"ResultOfMethodCallIgnored","UnusedReturnValue","WeakerAccess"})
public class ServerUtils
{
	private static File appDirectory=null, appFilesDirectory=null, phpFile=null;
	private static File nukkitDataDirectory=null, pocketmineDataDirectory=null;

	private static volatile Process serverProcess=null;
	private static volatile boolean starting=false;
	private static volatile boolean restarting=false;
	private static volatile long startGeneration=0;

	@SuppressLint("SdCardPath")
	public static void init(Context ctx)
	{
		TerminalSessionManager.init(ctx.getApplicationContext());
		appFilesDirectory=ctx.getFilesDir();
		if(appFilesDirectory==null)
		{
			ContextWrapper wrapper=new ContextWrapper(ctx);
			if(wrapper.getApplicationInfo().dataDir!=null)
			{
				appFilesDirectory=new File(wrapper.getApplicationInfo().dataDir,"files");
			}
			else
			{
				appFilesDirectory=new File("/data/user/0/"+ctx.getPackageName()+"/files/");
			}
		}
		appDirectory=appFilesDirectory.getParentFile();
		File cacheDir=ctx.getCodeCacheDir();
		File cachePhp=new File(cacheDir,"php");
		if(cachePhp.exists() && cachePhp.canExecute())
		{
			phpFile=cachePhp;
		}
		else
		{
			File old=new File(appDirectory,"php");
			phpFile=old.exists() ? old : cachePhp;
		}
	}

	public static File getAppDirectory()
	{
		return appDirectory;
	}

	public static File getAppFilesDirectory()
	{
		return appFilesDirectory;
	}

	public static File getDataDirectory()
	{
		File extDir=Environment.getExternalStorageDirectory();
		if(extDir==null) extDir=new File("/sdcard");
		if(nukkitDataDirectory==null) nukkitDataDirectory=new File(extDir,"Nukkit");
		if(pocketmineDataDirectory==null) pocketmineDataDirectory=new File(extDir,"PocketMine");
		File dir=MainActivity.nukkitMode ? nukkitDataDirectory : pocketmineDataDirectory;
		dir.mkdirs();
		return dir;
	}

	public static void killServer()
	{
		try
		{
			ConsoleFragment.logLine("[ZenithServer] Killing server...");
			startGeneration++;
			starting=false;
			TerminalSessionManager.stop();
			if(serverProcess!=null) serverProcess.destroy();
		}
		catch(Exception e)
		{
			Log.e("ZenithServer","killServer failed",e);
		}
	}

	public static boolean isRunning()
	{
		return TerminalSessionManager.isRunning();
	}

	public static boolean isStarting()
	{
		return starting;
	}

	public static boolean isRestarting()
	{
		return restarting;
	}

	@SuppressWarnings("SpellCheckingInspection")
	public static void runServer()
	{
		if(isRunning() || starting) return;
		starting=true;
		final long generation=++startGeneration;
		final boolean mode=MainActivity.nukkitMode;
		new Thread(() -> {
			try
			{
				File dataDirectory=getDataDirectory();
				File tmp=new File(dataDirectory,"tmp");
				if(!tmp.isDirectory() && tmp.exists()) tmp.delete();
				tmp.mkdirs();
				setPermission();
				String file=mode ? "/Nukkit.jar" : (new File(dataDirectory,"PocketMine-MP.phar").exists()
					? "/PocketMine-MP.phar" : "/src/pocketmine/PocketMine.php");
				File ini=new File(dataDirectory,"php.ini");
				if(!mode && !ini.exists()) createDefaultPhpIni(ini);
				String[] args=mode ? new String[]{
					getAppDirectory()+"/java/jre/bin/java","-Djline.terminal=off","-jar",
					new File(dataDirectory,file).getAbsolutePath(),MainActivity.ansiMode ? "enable-ansi" : "disable-ansi"
				} : new String[]{
					phpFile.getAbsolutePath(),"-c",ini.getAbsolutePath(),new File(dataDirectory,file).getAbsolutePath(),
					MainActivity.ansiMode ? "--enable-ansi" : "--disable-ansi","--no-wizard"
				};
				if(generation!=startGeneration) return;
				String[] environment=buildTerminalEnvironment(tmp);
				MainActivity.postMessage(MainActivity.ACTION_SERVER_START_PHASE,0,"启动终端");
				TerminalSessionManager.start(args[0],dataDirectory.getAbsolutePath(),args,environment);
				starting=false;
			}
			catch(Exception e)
			{
				starting=false;
				ConsoleFragment.logLine("[ZenithServer] Unable to start " + (mode ? "Java" : "PHP") + ".");
				ConsoleFragment.logLine(e.toString());
				MainActivity.postStartFailedWarning();
				MainActivity.postStopService();
			}
		}).start();
	}

	private static void createDefaultPhpIni(File ini) throws IOException
	{
		ini.getParentFile().mkdirs();
		FileOutputStream os=new FileOutputStream(ini);
		os.write(("zend.enable_gc=On\nzend.assertions=-1\n\nenable_dl=On\nallow_url_fopen=On\nmax_execution_time=0\nregister_argc_argv=On\n\nerror_reporting=-1\ndisplay_errors=stderr\ndisplay_startup_errors=On\n\ndefault_charset=\"UTF-8\"\n\nphar.readonly=Off\nphar.require_hash=On\n\nopcache.enable=1\nopcache.enable_cli=1\nopcache.save_comments=1\nopcache.load_comments=1\nopcache.fast_shutdown=0\nopcache.memory_consumption=128\nopcache.interned_strings_buffer=8\nopcache.max_accelerated_files=4000\nopcache.optimization_level=0xffffffff").getBytes(StandardCharsets.UTF_8));
		os.close();
	}

	private static String[] buildTerminalEnvironment(File tmp)
	{
		HashMap<String,String> values=new HashMap<>(System.getenv());
		values.put("TMPDIR",tmp.getAbsolutePath());
		values.put("TERM","xterm-256color");
		String[] result=new String[values.size()];
		int i=0;
		for(Map.Entry<String,String> entry:values.entrySet()) result[i++]=entry.getKey()+"="+entry.getValue();
		return result;
	}

	public static volatile boolean isManualStop=false;

	public static void restartServer()
	{
		new Thread(()->{
			restarting=true;
			isManualStop=true;
			ConsoleFragment.logLine("[ZenithServer] 正在重启服务器...");
			writeCommand("stop");
			try { Thread.sleep(2000); } catch(Exception ignored){}
			if(isRunning())
			{
				killServer();
				try { Thread.sleep(1000); } catch(Exception ignored){}
			}
			runServer();
			restarting=false;
		}).start();
	}

	public static boolean writeCommand(String cmd)
	{
		if(!isRunning()) return false;
		TerminalSessionManager.write(cmd);
		return true;
	}

	public static void walkSetPermission(File folder)
	{
		folder.setReadable(true,true);
		folder.setExecutable(true,true);
		File[] files=folder.listFiles();
		if(files==null)
		{
			return;
		}
		for(File file : files)
		{
			file.setReadable(true,true);
			file.setExecutable(true,true);
			if(file.isDirectory())
			{
				walkSetPermission(file);
			}
		}
	}

	public static void setPermission()
	{
		try
		{
			if(MainActivity.nukkitMode)
			{
				walkSetPermission(new File(appDirectory,"java"));
			}
			else
			{
				chmodExecutable(phpFile);
			}
		}
		catch(Exception e)
		{
			e.printStackTrace();
		}
	}

	private static void chmodExecutable(File file)
	{
		file.setExecutable(true,true);
		try
		{
			Runtime.getRuntime().exec(new String[]{getAppDirectory() + "/busybox","chmod","755",file.getAbsolutePath()}).waitFor();
		}
		catch(Exception ignored)
		{
			try
			{
				Runtime.getRuntime().exec(new String[]{"chmod","755",file.getAbsolutePath()}).waitFor();
			}
			catch(Exception ignored2)
			{
			}
		}
	}

	public static void copyStream(InputStream is,OutputStream os) throws IOException
	{
		copyStream(is,os,true);
	}

	public static void copyStream(InputStream is,OutputStream os,boolean close) throws IOException
	{
		int cou;
		byte[] buffer=new byte[8192];
		while((cou=is.read(buffer))!=-1)
		{
			os.write(buffer,0,cou);
		}
		if(close)
		{
			is.close();
			os.close();
		}
	}

	public static URLConnection openNetConnection(String url) throws Exception
	{
		URL req=new URL(url);
		URLConnection connection=req.openConnection();
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(30000);
		connection.connect();
		return connection;
	}

	public static void installBinary(File target,Context ctx,String filename,String friendlyName) throws Exception
	{
		AssetManager assets=ctx.getAssets();
		ArrayList<String> ABIS=new ArrayList<>(), supportedABIS=new ArrayList<>();
		if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
		{
			Collections.addAll(ABIS,Build.SUPPORTED_ABIS);
		}
		else
		{
			ABIS.add(Build.CPU_ABI);
			if(Build.CPU_ABI2!=null && !Build.CPU_ABI.equals(Build.CPU_ABI2))
			{
				ABIS.add(Build.CPU_ABI2);
			}
		}
		Collections.addAll(supportedABIS,Objects.requireNonNull(assets.list(filename)));
		InputStream data=null;
		boolean compressed=false;
		for(String ABI : ABIS)
		{
			if(supportedABIS.contains(ABI + ".tar.xz"))
			{
				compressed=true;
				data=assets.open(filename + "/" + ABI + ".tar.xz");
				break;
			}
			if(supportedABIS.contains(ABI))
			{
				data=assets.open(filename + "/" + ABI);
				break;
			}
		}
		if(data==null)
		{
			throw new ABINotSupportedException(friendlyName);
		}
		target.delete();
		File writeTo=compressed ? new File(target + ".tar.xz") : target;
		copyStream(data,new FileOutputStream(writeTo));
		if(compressed)
		{
			Runtime.getRuntime().exec(new String[]{appDirectory+"/busybox","tar","-xf",writeTo.getAbsolutePath()},new String[0],appDirectory).waitFor();
			writeTo.delete();
		}
		chmodExecutable(target);
	}

	public static void installPHP(Context ctx,String version) throws Exception
	{
		installBinary(new File(getAppDirectory(),"php"),ctx,"php" + version,"PHP" + version);
	}

	public static void installPhpFromAsset(Context ctx,String filename) throws Exception
	{
		File appDir=getAppDirectory();
		File phpTarget=new File(appDir,"php");
		if(phpTarget.isDirectory())
		{
			deleteDirectory(phpTarget);
		}
		phpTarget.delete();
		File xzFile=new File(appDir,filename+".tar.xz");
		copyStream(ctx.getAssets().open("php/"+filename+".tar.xz"),new FileOutputStream(xzFile));
		File busyboxFile=new File(appDir,"busybox");
		ProcessBuilder pb=new ProcessBuilder(busyboxFile.getAbsolutePath(),"tar","-xJf",xzFile.getAbsolutePath());
		pb.directory(appDir);
		pb.redirectErrorStream(true);
		Process proc=pb.start();
		BufferedReader r=new BufferedReader(new InputStreamReader(proc.getInputStream()));
		StringBuilder out=new StringBuilder();String l;
		while((l=r.readLine())!=null) out.append(l).append("\n");
		r.close();
		int code=proc.waitFor();
		Log.d("ZenithServer","tar exit="+code+" out="+out.toString());
		xzFile.delete();
		if(code!=0) throw new RuntimeException("解压失败("+code+"):\n"+out.toString());
		File extracted=new File(appDir,filename);
		if(!extracted.exists())
		{
			String listing=appDir.getAbsolutePath()+" 下文件: ";
			String[] children=appDir.list();
			if(children!=null) for(String c:children) listing+=c+" ";
			Log.e("ZenithServer","未找到 "+filename+" 目录文件: "+listing);
			throw new RuntimeException("未找到 "+filename+"\n"+listing);
		}
		extracted.renameTo(phpTarget);
		if(!phpTarget.exists())
		{
			throw new RuntimeException("重命名失败");
		}
		chmodExecutable(phpTarget);
		File cacheTarget=new File(ctx.getCodeCacheDir(),"php");
		copyStream(new FileInputStream(phpTarget),new FileOutputStream(cacheTarget));
		chmodExecutable(cacheTarget);
		phpFile=phpTarget;
	}

	private static File findPhpBinary(File dir)
	{
		File[] files=dir.listFiles();
		if(files==null) return null;
		for(File f:files)
		{
			if(f.isFile() && f.getName().equals("php")) return f;
		}
		for(File f:files)
		{
			if(f.isDirectory())
			{
				File found=findPhpBinary(f);
				if(found!=null) return found;
			}
		}
		return null;
	}

	private static void deleteDirectory(File dir)
	{
		File[] files=dir.listFiles();
		if(files!=null)
		{
			for(File f:files)
			{
				if(f.isDirectory()) deleteDirectory(f);
				f.delete();
			}
		}
		dir.delete();
	}

	public static File getPhpFile()
	{
		return phpFile;
	}

	public static void installBusybox(Context ctx) throws Exception
	{
		File target=new File(getAppDirectory(),"busybox");
		if(!target.exists())
		{
			installBinary(target,ctx,"busybox","Busybox");
		}
	}

	public static void mountJavaLibrary() throws Exception
	{
		String suCmd=ConfigProvider.getBoolean("KusudMode",false) ? "ku.sud" : "su";
		String busybox=ServerUtils.getAppDirectory()+"/busybox";
		Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" mount -o rw,remount /"}).waitFor();
		if(!new File("/lib").exists())
		{
			Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" mkdir /lib"}).waitFor();
		}
		else
		{
			Runtime.getRuntime().exec(new String[]{suCmd,"-c",busybox+" umount /lib"}).waitFor();
		}
		Runtime.getRuntime()
			.exec(new String[]{suCmd,"-c",busybox+" mount -o bind "+ServerUtils.getAppDirectory()+"/java/lib /lib"})
			.waitFor();
		if(javaLibraryNotFound())
		{
			throw new RuntimeException("Mount failed.");
		}
	}

	public static boolean installedPHP()
	{
		return new File(getAppDirectory(),"php").exists();
	}

	public static boolean installedJava()
	{
		return new File(getAppDirectory(),"java/jre/bin/java").exists();
	}

	public static boolean javaLibraryNotFound()
	{
		String[] list=new File("/lib").list();
		if(list!=null)
		{
			for(String f : list)
			{
				if(f.contains("ld-linux.so"))
				{
					return false;
				}
			}
		}
		return true;
	}

	public static boolean installedServerSoftware()
	{
		if(MainActivity.nukkitMode)
		{
			return new File(getDataDirectory(),"Nukkit.jar").exists();
		}
		else
		{
			return new File(getDataDirectory(),"PocketMine-MP.phar").exists() || new File(getDataDirectory(),"src")
				.exists();
		}
	}
}
